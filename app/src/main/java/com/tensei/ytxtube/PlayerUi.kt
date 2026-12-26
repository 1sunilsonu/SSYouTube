
package com.tensei.ytxtube

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.HapticFeedbackConstants
import android.view.View
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ThumbDown
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material.icons.outlined.WatchLater
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.ThumbDown
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.WatchLater
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.fastCoerceIn
import androidx.compose.ui.util.fastRoundToInt
import androidx.compose.ui.zIndex
import androidx.core.graphics.drawable.toBitmap
import coil.compose.AsyncImage
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sign
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal val StageTopGap = 0.dp
internal val StageSideGap = 0.dp
internal val StageRadius = 0.dp
internal val MiniHeight = 66.dp
internal val MiniRadius = 20.dp
internal val MiniThumbStart = 8.dp
internal val MiniThumbWidth = 88.dp
internal val MiniThumbHeight = 50.dp
internal val MiniThumbRadius = 12.dp

internal const val StageMinAspect = 0.8f
internal const val StageMaxAspect = 2.4f

internal const val StageFrameAspect = 16f / 9f

internal const val AudioStageAspect = 2.5f

private const val DetailsFadeStart = 0.55f

/** Zero-overhead static GPU ambient tint (no infinite 120fps redraws or offscreen layer capture while scrolling). */
@Composable
private fun PlayerAmbientBackground(
    morph: PlayerMorph,
    dominantColor: Color,
    isDark: Boolean,
    isAmoled: Boolean,
    pageColor: Color,
    miniColor: Color,
    isMusicMode: Boolean,
    stageAspect: Float,
    top: Dp,
) {
    val ambientColorState = animateColorAsState(dominantColor, tween(500), label = "ambient")
    Box(
        Modifier
            .fillMaxSize()
            .drawBehind {
                val p = morph.progress.value
                drawRect(lerpColor(miniColor, pageColor, ramp(p, 0f, 0.6f)))
                if (isAmoled || isMusicMode || size.width < 10f || size.height < 10f) return@drawBehind
                val ambientColor = ambientColorState.value
                val bodyStrength = if (isDark) 0.24f else 0.16f
                val aspect = stageAspect.coerceAtLeast(0.5f)
                val startY = top.toPx() + (size.width / aspect * 0.35f).coerceAtLeast(0f)
                val glowReach = minOf(size.height * 0.55f, size.width * 1.25f).coerceAtLeast(startY + 50f)
                drawRect(
                    Brush.verticalGradient(
                        colors = listOf(
                            ambientColor.copy(alpha = bodyStrength),
                            ambientColor.copy(alpha = bodyStrength * 0.45f),
                            Color.Transparent,
                        ),
                        startY = startY,
                        endY = glowReach,
                    ),
                )
            }
    )
}

@Composable
fun PlayerScreen(
    state: PlayerState,
    morph: PlayerMorph,
    onOpen: (VideoItem) -> Unit,
    onCollapse: () -> Unit,
    onFullscreen: () -> Unit,
    onSignIn: () -> Unit,
) {
    val c = MaterialTheme.colorScheme
    val item = state.current ?: return
    val isLiveStream = state.details?.item?.isLive == true || item.isLive
    LaunchedEffect(state.sheet, item.id, isLiveStream) {
        if (state.sheet == PlayerSheet.Comments && isLiveStream) {
            val channelHint = state.details?.item?.channelUrl?.substringAfterLast('/')?.takeIf { it.startsWith("UC") }
                ?: state.accountState?.channelId
            state.liveChat.start(item.id, channelHint)
        } else {
            state.liveChat.stop()
        }
    }
    DisposableEffect(Unit) {
        onDispose { state.liveChat.stop() }
    }

    val interactive = state.expanded || morph.dragging
    val showDetails by remember { derivedStateOf { state.expanded || morph.dragging || morph.progress.value > DetailsFadeStart } }
    val showMorphingMini by remember { derivedStateOf { morph.dragging || morph.progress.value < 0.98f } }
    val details = state.details
    val related = remember(details?.related) { details?.related.orEmpty().distinctBy { it.id } }
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    var descriptionOpen by remember(item.id) { mutableStateOf(false) }

    val context = LocalContext.current
    var dominantColor by remember(item.id) { mutableStateOf(c.primaryContainer) }
    LaunchedEffect(item.thumbnail) {
        val thumb = item.thumbnail ?: return@LaunchedEffect
        withContext(Dispatchers.IO) {
            runCatching {
                val req = ImageRequest.Builder(context).data(thumb).size(32).allowHardware(false).build()
                val bm = (context.imageLoader.execute(req) as? SuccessResult)?.drawable?.toBitmap(1, 1)
                bm?.getPixel(0, 0)?.let { pixel ->
                    withContext(Dispatchers.Main) {
                        dominantColor = Color(pixel)
                    }
                }
            }
        }
    }

    val isDark = isDarkTheme()
    val isAmoled = ThemeSettings.mode == "amoled"
    val pageColor = if (isAmoled) Color.Black else c.surface
    val miniColor = when {
        isAmoled -> Color(0xFF000000)
        isDark -> Color(0xFF1A1A1E)
        else -> Color(0xFFFFFFFF)
    }

    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer {
                val p = morph.progress.value
                // Skip expensive custom RoundRectClip when fully expanded (prevents full-screen offscreen clip during scroll)
                if (p >= 0.999f) {
                    clip = false
                    return@graphicsLayer
                }
                val g = morph.geometry ?: return@graphicsLayer
                val full = Rect(Offset.Zero, size)
                val frame = Rect(
                    lerpF(g.miniCard.left, full.left, p), lerpF(g.miniCard.top, full.top, p),
                    lerpF(g.miniCard.right, full.right, p), lerpF(g.miniCard.bottom, full.bottom, ramp(p, 0.3f)),
                )
                shape = RoundRectClip(frame, lerpF(g.miniRadius, 0f, p.coerceIn(0f, 1f)))
                clip = true
            }
            .then(if (interactive) Modifier.pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } } else Modifier),
    ) {
        PlayerAmbientBackground(
            morph = morph,
            dominantColor = dominantColor,
            isDark = isDark,
            isAmoled = isAmoled,
            pageColor = pageColor,
            miniColor = miniColor,
            isMusicMode = state.isMusicMode,
            stageAspect = state.stageAspect,
            top = top,
        )

        ActionMessage(state, Modifier.align(Alignment.BottomCenter).zIndex(1f).padding(bottom = bottom + 24.dp))
        if (state.isMusicMode) {
            val p = morph.progress.value
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        alpha = ramp(p, 0.35f)
                        translationY = lerpF(48f, 0f, ramp(p, 0.35f))
                    }
            ) {
                BitChordMusicPlayer(
                    state = state,
                    onCollapse = onCollapse,
                    dominantColor = dominantColor,
                    top = top,
                    bottom = bottom,
                )
            }
        } else {
            val screenConfig = androidx.compose.ui.platform.LocalConfiguration.current
            val isWide = TvMode.isTv || screenConfig.screenWidthDp >= 640
            val listState = rememberLazyListState()

            LaunchedEffect(item.id) {
                listState.scrollToItem(0)
            }

            // Pre-fetch next batch cleanly before user reaches bottom
            LaunchedEffect(listState, item.id) {
                snapshotFlow {
                    val layout = listState.layoutInfo
                    val total = layout.totalItemsCount
                    val lastVisible = layout.visibleItemsInfo.lastOrNull()?.index ?: 0
                    Triple(lastVisible, total, state.relatedLoadingMore)
                }
                    .distinctUntilChanged()
                    .collect { (lastVisible, total, busy) ->
                        if (total > 2 && lastVisible >= total - 6 && state.relatedHasMore && !busy) {
                            state.loadMoreRelated()
                        }
                    }
            }

            // Top up automatically if initial list has fewer than 10 songs
            LaunchedEffect(item.id, related.size, state.loading) {
                if (!state.loading && related.size in 1..9 && state.relatedHasMore && !state.relatedLoadingMore) {
                    state.loadMoreRelated()
                }
            }

            if (isWide) {
                Row(Modifier.fillMaxSize()) {
                    Column(
                        Modifier
                            .weight(0.60f)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState())
                    ) {
                        Spacer(Modifier.height(top))
                        Box(Modifier.zIndex(2f)) {
                            VideoStage(state, morph, onCollapse, onFullscreen, interactive)
                        }
                        if (showDetails) {
                            VideoDetailsBlock(state, item, details, c, descriptionOpen, { descriptionOpen = !descriptionOpen }, isLiveStream)
                        }
                        Spacer(Modifier.height(bottom + 32.dp))
                    }
                    Column(
                        Modifier
                            .weight(0.40f)
                            .fillMaxHeight()
                    ) {
                        Spacer(Modifier.height(top))
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(bottom = bottom + 32.dp),
                        ) {
                            item(key = "wideMoreTitle", contentType = "header") { SectionTitle("More videos") }
                            if (related.isNotEmpty()) {
                                items(
                                    items = related,
                                    key = { "wide-rel-" + it.id },
                                    contentType = { "video_row" },
                                ) { video ->
                                    Box(Modifier.padding(horizontal = 14.dp, vertical = 2.dp)) { VideoRow(video, onClick = { onOpen(video) }) }
                                }
                                if (state.relatedHasMore) {
                                    item(key = "wideLoadMoreTrigger", contentType = "loader") {
                                        LaunchedEffect(related.size, state.relatedLoadingMore) {
                                            if (!state.relatedLoadingMore) state.loadMoreRelated()
                                        }
                                        Box(Modifier.fillMaxWidth().padding(vertical = 20.dp), Alignment.Center) {
                                            CircularProgressIndicator(color = c.primary, strokeWidth = 3.dp, modifier = Modifier.size(26.dp))
                                        }
                                    }
                                }
                            } else if (state.loading) {
                                item(key = "wideLoading", contentType = "loader") {
                                    Box(Modifier.fillMaxWidth().padding(top = 40.dp), Alignment.Center) {
                                        CircularProgressIndicator(color = c.primary, strokeWidth = 4.dp, modifier = Modifier.size(32.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                Column(Modifier.fillMaxSize()) {
                    Spacer(Modifier.height(top))

                    Box(Modifier.zIndex(2f)) {
                        VideoStage(state, morph, onCollapse, onFullscreen, interactive)
                    }

                    if (!showDetails) Spacer(Modifier.weight(1f)) else
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .weight(1f)
                            .zIndex(0f)
                            .nestedScroll(morph.nestedScroll)
                            .graphicsLayer {
                                val p = morph.progress.value
                                alpha = ramp(p, DetailsFadeStart)
                                val g = morph.geometry
                                translationY = if (g != null && p < 0.98f) {
                                    lerpF(g.miniThumb.bottom - g.stage.bottom, 0f, p)
                                } else {
                                    0f
                                }
                            },
                        contentPadding = PaddingValues(bottom = bottom + 32.dp),
                    ) {
                        item(key = "info", contentType = "details") {
                            VideoDetailsBlock(state, item, details, c, descriptionOpen, { descriptionOpen = !descriptionOpen }, isLiveStream)
                        }
                        if (related.isNotEmpty()) {
                            item(key = "moreTitle", contentType = "header") { SectionTitle("More videos") }
                            items(
                                items = related,
                                key = { "rel-" + it.id },
                                contentType = { "video_row" },
                            ) { video ->
                                Box(Modifier.padding(horizontal = 20.dp)) { VideoRow(video, onClick = { onOpen(video) }) }
                            }
                            if (state.relatedHasMore) {
                                item(key = "loadMoreTrigger", contentType = "loader") {
                                    LaunchedEffect(related.size, state.relatedLoadingMore) {
                                        if (!state.relatedLoadingMore) state.loadMoreRelated()
                                    }
                                    Box(Modifier.fillMaxWidth().padding(vertical = 20.dp), Alignment.Center) {
                                        CircularProgressIndicator(color = c.primary, strokeWidth = 3.dp, modifier = Modifier.size(26.dp))
                                    }
                                }
                            }
                        } else if (state.loading) {
                            item(key = "loading", contentType = "loader") {
                                Box(Modifier.fillMaxWidth().padding(top = 40.dp), Alignment.Center) {
                                    CircularProgressIndicator(color = c.primary, strokeWidth = 4.dp, modifier = Modifier.size(32.dp))
                                }
                            }
                        }
                    }
                }
            }
            if (interactive) BottomGestureGuard(Modifier.align(Alignment.BottomCenter))
            if (showMorphingMini) MorphingMiniDetails(state, morph)
        }

        if (state.sheet == PlayerSheet.Comments) {
            val detailItem = state.details?.item
            if (isLiveStream) {
                LiveChatPanel(
                    state.liveChat,
                    onSignIn = onSignIn,
                    onClose = { state.sheet = null },
                )
            } else {
                val screenW = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp.dp
                val videoBottom = top + top + (screenW - StageSideGap * 2) / state.stageAspect
                CommentsPanel(
                    state.comments,
                    partialTop = videoBottom + 10.dp,
                    onClose = { state.sheet = null },
                    creatorAvatar = detailItem?.avatar,
                    creatorName = detailItem?.channel.orEmpty(),
                )
            }
        }
    }
}

@Composable
private fun VideoStage(state: PlayerState, morph: PlayerMorph, onCollapse: () -> Unit, onFullscreen: () -> Unit, interactive: Boolean) {
    val reduced = rememberReducedMotion()
    val scope = rememberCoroutineScope()

    val aspect by animateFloatAsState(
        state.stageAspect,
        if (reduced) snap() else spring(dampingRatio = 1f, stiffness = 380f),
        label = "stageAspect",
    )
    val pullUp = remember { Animatable(0f) }
    val pullDistance = with(LocalDensity.current) { FullscreenPull.toPx() }

    var decided by remember { mutableStateOf(false) }
    var pulling by remember { mutableStateOf(false) }
    val stage = Modifier
        .padding(horizontal = StageSideGap)
        .fillMaxWidth()
        .aspectRatio(aspect)
        .graphicsLayer {
            val k = 1f + 0.06f * (1f - exp(-pullUp.value / (pullDistance * 1.5f)))
            scaleX = k
            scaleY = k
            transformOrigin = TransformOrigin(0.5f, 0f)
        }
        .graphicsLayer {
            val g = morph.geometry
            val p = morph.progress.value
            if (g != null) {
                val f = g.videoFrame(size, p)
                scaleX = f.scale
                scaleY = f.scale
                transformOrigin = TransformOrigin(0f, 0f)
                translationX = f.offset.x
                translationY = f.offset.y
                shape = RoundRectClip(f.window, lerpF(g.thumbRadius / f.startScale, g.stageRadius, p.coerceIn(0f, 1f)))
            } else {
                shape = RoundedCornerShape(StageRadius)
            }
            clip = false
            shadowElevation = 14.dp.toPx() * (1f - p).coerceIn(0f, 1f)
            ambientShadowColor = Color.Black.copy(alpha = 0.25f)
            spotShadowColor = Color.Black.copy(alpha = 0.35f)
        }
        .draggable(
            state = rememberDraggableState { delta ->
                if (!decided) {
                    decided = true
                    pulling = delta < 0f && state.expanded && !state.fullscreen && !AudioOnly.enabled && morph.progress.value >= 0.999f
                }
                if (pulling) scope.launch(start = CoroutineStart.UNDISPATCHED) { pullUp.snapTo((pullUp.value - delta).coerceAtLeast(0f)) }
                else morph.dragBy(delta)
            },
            orientation = Orientation.Vertical,
            onDragStopped = { velocity ->
                val wasPulling = pulling
                decided = false
                pulling = false
                if (wasPulling) {
                    if (pullUp.value > pullDistance || velocity < -PlayerMorph.FLING_PX_PER_S) onFullscreen()
                    if (reduced) pullUp.snapTo(0f) else pullUp.animateTo(0f, spring(dampingRatio = 0.8f, stiffness = 500f))
                } else {
                    morph.settle(velocity, reduced)
                }
            },
        )

    val controlsAlpha = { ramp(morph.progress.value, 0.7f) }
    if (AudioOnly.enabled) {
        AudioOnlyStage(
            state = state,
            interactive = interactive,
            onInactiveTap = { state.expanded = true },
            progress = { morph.progress.value },
            controlsAlpha = controlsAlpha,
            modifier = stage,
        )
    } else {
        VideoContent(
            state = state,
            fullscreen = false,
            interactive = interactive,
            onInactiveTap = { state.expanded = true },
            onCollapse = onCollapse,
            onToggleFullscreen = onFullscreen,
            controlsAlpha = controlsAlpha,
            portraitEdgeScrub = true,
            modifier = stage,
        )
    }
}

private val FullscreenPull = 96.dp

/** Design 26 (Dual Bubble Split): 3D crystal water-droplet ring around the Channel Avatar. */
private fun Modifier.dualBubbleAvatarRing(isLight: Boolean): Modifier = drawWithCache {
    if (size.width < 1f || size.height < 1f) {
        return@drawWithCache onDrawBehind {}
    }
    val minDim = size.minDimension.coerceAtLeast(1f)
    val center = Offset(size.width / 2f, size.height / 2f)
    val outerRadius = minDim / 2f

    val dropletBase = Brush.radialGradient(
        0.00f to Color.White.copy(alpha = if (isLight) 0.55f else 0.18f),
        0.65f to Color(0xFFD8E9F8).copy(alpha = if (isLight) 0.52f else 0.14f),
        0.88f to Color(0xFF7B93B2).copy(alpha = if (isLight) 0.42f else 0.36f),
        1.00f to Color(0xFF3E5068).copy(alpha = if (isLight) 0.36f else 0.54f),
        center = center,
        radius = outerRadius,
    )

    val topLeftShine = Brush.radialGradient(
        colors = listOf(
            Color.White.copy(alpha = if (isLight) 0.96f else 0.72f),
            Color.White.copy(alpha = if (isLight) 0.28f else 0.14f),
            Color.Transparent,
        ),
        center = Offset(size.width * 0.28f, size.height * 0.22f),
        radius = minDim * 0.46f,
    )

    val outerRim = Brush.verticalGradient(
        0.0f to Color.White.copy(alpha = if (isLight) 0.98f else 0.76f),
        0.5f to Color(0xFF7D95B3).copy(alpha = if (isLight) 0.48f else 0.32f),
        1.0f to Color.White.copy(alpha = if (isLight) 0.92f else 0.58f),
    )

    val topArc = Brush.linearGradient(
        colors = listOf(
            Color.White.copy(alpha = if (isLight) 0.98f else 0.85f),
            Color.Transparent,
        ),
        start = Offset(size.width * 0.14f, size.height * 0.12f),
        end = Offset(size.width * 0.74f, size.height * 0.54f),
    )

    val strokePx = 1.4.dp.toPx()
    val arcPx = 1.8.dp.toPx()
    val insetPx = 2.4.dp.toPx()

    onDrawBehind {
        drawCircle(brush = dropletBase, radius = outerRadius, center = center)
        drawCircle(brush = topLeftShine, radius = outerRadius, center = center)
        drawCircle(brush = outerRim, radius = outerRadius - strokePx / 2f, center = center, style = Stroke(width = strokePx))
        val arcSize = (minDim - insetPx * 2f).coerceAtLeast(4f)
        drawArc(
            brush = topArc,
            startAngle = 195f,
            sweepAngle = 105f,
            useCenter = false,
            topLeft = Offset(insetPx, insetPx),
            size = Size(arcSize, arcSize),
            style = Stroke(width = arcPx, cap = StrokeCap.Round),
        )
    }
}

/** Design 26 (Dual Bubble Split): Glossy 3D ruby-red glass pill (Subscribe) / crystal frosted glass pill (Subscribed). */
private fun Modifier.rubyGlassSubscribePill(subscribed: Boolean, isLight: Boolean): Modifier = drawWithCache {
    if (size.width < 1f || size.height < 1f) {
        return@drawWithCache onDrawBehind {}
    }
    val radius = size.height / 2f
    val corner = CornerRadius(radius, radius)
    val minDim = size.minDimension.coerceAtLeast(1f)

    val fillBrush = if (!subscribed) {
        Brush.verticalGradient(
            0.00f to Color(0xFFFF5C6C),
            0.42f to Color(0xFFE01E37),
            0.84f to Color(0xFFB11226),
            1.00f to Color(0xFFD92638),
        )
    } else {
        Brush.radialGradient(
            0.00f to Color.White.copy(alpha = if (isLight) 0.65f else 0.22f),
            0.60f to Color(0xFFDCEAF8).copy(alpha = if (isLight) 0.50f else 0.14f),
            1.00f to Color(0xFF5A6B82).copy(alpha = if (isLight) 0.28f else 0.36f),
            center = Offset(size.width * 0.5f, size.height * 0.46f),
            radius = (size.maxDimension * 0.6f).coerceAtLeast(1f),
        )
    }

    val topGloss = Brush.verticalGradient(
        0.00f to Color.White.copy(alpha = if (!subscribed) 0.56f else if (isLight) 0.88f else 0.42f),
        0.46f to Color.White.copy(alpha = if (!subscribed) 0.08f else 0.06f),
        0.52f to Color.Transparent,
    )

    val bottomCaustic = Brush.radialGradient(
        colors = listOf(
            if (!subscribed) Color(0xFFFF9AA8).copy(alpha = 0.55f) else Color.White.copy(alpha = if (isLight) 0.72f else 0.34f),
            Color.Transparent,
        ),
        center = Offset(size.width * 0.52f, size.height * 0.90f),
        radius = minDim * 0.92f,
    )

    val rimBrush = Brush.verticalGradient(
        0.0f to Color.White.copy(alpha = if (!subscribed) 0.78f else if (isLight) 0.96f else 0.68f),
        0.5f to if (!subscribed) Color(0xFFFF7A8A).copy(alpha = 0.35f) else Color(0xFF7B91AC).copy(alpha = 0.34f),
        1.0f to Color.White.copy(alpha = if (!subscribed) 0.55f else if (isLight) 0.86f else 0.46f),
    )

    val strokePx = 1.3.dp.toPx()
    val insetPx = 2.6.dp.toPx()

    onDrawBehind {
        drawRoundRect(brush = fillBrush, cornerRadius = corner)
        drawRoundRect(brush = topGloss, cornerRadius = corner)
        drawRoundRect(brush = bottomCaustic, cornerRadius = corner)
        drawRoundRect(brush = rimBrush, cornerRadius = corner, style = Stroke(width = strokePx))

        val specW = (size.width - insetPx * 6f).coerceAtLeast(4f)
        drawLine(
            brush = Brush.horizontalGradient(
                listOf(Color.Transparent, Color.White.copy(alpha = if (!subscribed) 0.72f else 0.85f), Color.Transparent),
            ),
            start = Offset(insetPx * 3f, insetPx),
            end = Offset(insetPx * 3f + specW, insetPx),
            strokeWidth = 1.5.dp.toPx(),
            cap = StrokeCap.Round,
        )
    }
}

@Composable
private fun SubscribeButton(subscribed: Boolean, onClick: () -> Unit) {
    val isLight = !isSystemInDarkTheme() && ThemeSettings.mode != "dark" && ThemeSettings.mode != "amoled"
    val textColor = when {
        !subscribed -> Color.White
        isLight -> Color(0xFF141820)
        else -> Color.White
    }
    val glowShadow = if (!subscribed) Color(0xFFE01E37).copy(alpha = 0.46f) else Color.Black.copy(alpha = if (isLight) 0.16f else 0.38f)

    Row(
        modifier = Modifier
            .squishOn(subscribed)
            .height(38.dp)
            .shadow(
                elevation = if (!subscribed) 10.dp else 6.dp,
                shape = CircleShape,
                ambientColor = glowShadow,
                spotColor = glowShadow,
            )
            .pressable(onClick = onClick)
            .clip(CircleShape)
            .rubyGlassSubscribePill(subscribed = subscribed, isLight = isLight)
            .animateContentSize(spring(dampingRatio = 0.7f, stiffness = 500f))
            .padding(horizontal = if (subscribed) 13.dp else 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (subscribed) {
            FlourishIcon(Icons.Rounded.NotificationsActive, null, active = subscribed, kind = Flourish.Ring, tint = textColor, size = 15.dp)
            Spacer(Modifier.width(5.dp))
        }
        Text(
            if (subscribed) I18n.t("subscribed", "Subscribed") else I18n.t("subscribe", "Subscribe"),
            color = textColor,
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp,
            letterSpacing = 0.1.sp,
        )
    }
}

private fun View.actionBarHaptic(
    vibrator: Vibrator?,
    durationMs: Long = 10L,
    amplitude: Int = 115,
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

/** GPU-cached frosted pearl/obsidian Liquid Glass track with subtle rainbow rim (zero scroll lag). */
private fun Modifier.rainbowFrostedTrack(isLight: Boolean, isAmoled: Boolean): Modifier = drawWithCache {
    if (size.width < 1f || size.height < 1f) {
        return@drawWithCache onDrawBehind {}
    }
    val radius = size.height / 2f
    val corner = CornerRadius(radius, radius)

    val trackFill = Brush.horizontalGradient(
        colors = when {
            isLight -> listOf(
                Color(0xFFD6EEF8).copy(alpha = 0.90f),
                Color(0xFFEAF1FA).copy(alpha = 0.92f),
                Color(0xFFF6DFE9).copy(alpha = 0.90f),
            )
            isAmoled -> listOf(
                Color(0xFF101620).copy(alpha = 0.92f),
                Color(0xFF161520).copy(alpha = 0.92f),
                Color(0xFF1D131C).copy(alpha = 0.92f),
            )
            else -> listOf(
                Color(0xFF1B2838).copy(alpha = 0.88f),
                Color(0xFF222736).copy(alpha = 0.90f),
                Color(0xFF31202C).copy(alpha = 0.88f),
            )
        },
    )

    val topSheen = Brush.verticalGradient(
        0.0f to Color.White.copy(alpha = if (isLight) 0.72f else 0.22f),
        0.48f to Color.Transparent,
        1.0f to Color.White.copy(alpha = if (isLight) 0.24f else 0.06f),
    )

    val rainbowRim = Brush.horizontalGradient(
        colors = listOf(
            Color(0xFF4CC9F0).copy(alpha = if (isLight) 0.60f else 0.72f),
            Color(0xFF72EFDD).copy(alpha = if (isLight) 0.50f else 0.62f),
            Color(0xFFFFD166).copy(alpha = if (isLight) 0.55f else 0.68f),
            Color(0xFFFF4D6D).copy(alpha = if (isLight) 0.60f else 0.75f),
            Color(0xFFC77DFF).copy(alpha = if (isLight) 0.58f else 0.72f),
        ),
    )

    val strokePx = 1.25.dp.toPx()

    onDrawBehind {
        drawRoundRect(brush = trackFill, cornerRadius = corner)
        drawRoundRect(brush = topSheen, cornerRadius = corner)
        drawRoundRect(
            brush = rainbowRim,
            cornerRadius = corner,
            style = Stroke(width = strokePx),
        )
    }
}

/** GPU-cached 3D bulging convex rainbow water-droplet lens that slides smoothly across buttons. */
private fun Modifier.rainbowDropletLens(isLight: Boolean): Modifier = drawWithCache {
    if (size.width < 1f || size.height < 1f) {
        return@drawWithCache onDrawBehind {}
    }
    val radius = size.height / 2f
    val corner = CornerRadius(radius, radius)
    val minDim = size.minDimension.coerceAtLeast(1f)

    val dropletBody = Brush.radialGradient(
        0.00f to Color.White.copy(alpha = if (isLight) 0.42f else 0.18f),
        0.56f to Color.White.copy(alpha = if (isLight) 0.22f else 0.09f),
        0.84f to Color(0xFF5A6B82).copy(alpha = if (isLight) 0.22f else 0.34f),
        1.00f to Color(0xFF2B3545).copy(alpha = if (isLight) 0.34f else 0.52f),
        center = Offset(size.width * 0.50f, size.height * 0.48f),
        radius = (size.maxDimension * 0.55f).coerceAtLeast(1f),
    )

    val topLeftGlow = Brush.radialGradient(
        colors = listOf(
            Color.White.copy(alpha = if (isLight) 0.94f else 0.64f),
            Color.White.copy(alpha = if (isLight) 0.26f else 0.14f),
            Color.Transparent,
        ),
        center = Offset(size.width * 0.30f, size.height * 0.22f),
        radius = minDim * 0.54f,
    )

    val bottomCaustic = Brush.radialGradient(
        colors = listOf(
            Color.White.copy(alpha = if (isLight) 0.78f else 0.44f),
            Color(0xFFB8D8FF).copy(alpha = if (isLight) 0.28f else 0.16f),
            Color.Transparent,
        ),
        center = Offset(size.width * 0.52f, size.height * 0.85f),
        radius = minDim * 0.46f,
    )

    val rainbowRim = Brush.sweepGradient(
        colors = listOf(
            Color(0xFFFF4D6D),
            Color(0xFFFFD166),
            Color(0xFF72EFDD),
            Color(0xFF4CC9F0),
            Color(0xFFC77DFF),
            Color(0xFFFF4D6D),
        ),
        center = Offset(size.width / 2f, size.height / 2f),
    )

    val topCrescent = Brush.linearGradient(
        colors = listOf(
            Color.White.copy(alpha = if (isLight) 0.98f else 0.86f),
            Color.Transparent,
        ),
        start = Offset(size.width * 0.16f, size.height * 0.14f),
        end = Offset(size.width * 0.72f, size.height * 0.52f),
    )

    val bottomCrescent = Brush.linearGradient(
        colors = listOf(
            Color.Transparent,
            Color.White.copy(alpha = if (isLight) 0.92f else 0.62f),
            Color.Transparent,
        ),
        start = Offset(size.width * 0.22f, size.height * 0.86f),
        end = Offset(size.width * 0.78f, size.height * 0.86f),
    )

    val rimPx = 1.65.dp.toPx()
    val crescentPx = 2.0.dp.toPx()
    val insetPx = 3.0.dp.toPx()

    onDrawBehind {
        drawRoundRect(brush = dropletBody, cornerRadius = corner)
        drawRoundRect(brush = topLeftGlow, cornerRadius = corner)
        drawRoundRect(brush = bottomCaustic, cornerRadius = corner)
        drawRoundRect(brush = rainbowRim, cornerRadius = corner, style = Stroke(width = rimPx))

        val arcW = (size.width - insetPx * 2f).coerceAtLeast(4f)
        val arcH = (size.height - insetPx * 2f).coerceAtLeast(4f)
        drawArc(
            brush = topCrescent,
            startAngle = 195f,
            sweepAngle = 102f,
            useCenter = false,
            topLeft = Offset(insetPx, insetPx),
            size = Size(arcW, arcH),
            style = Stroke(width = crescentPx, cap = StrokeCap.Round),
        )
        drawArc(
            brush = bottomCrescent,
            startAngle = 38f,
            sweepAngle = 104f,
            useCenter = false,
            topLeft = Offset(insetPx, insetPx),
            size = Size(arcW, arcH),
            style = Stroke(width = crescentPx * 0.85f, cap = StrokeCap.Round),
        )
    }
}

private data class DropletActionSpec(
    val icon: ImageVector,
    val label: String,
    val active: Boolean,
    val activeColor: Color?,
    val flourish: Flourish,
    val description: String,
    val onClick: () -> Unit,
)

@Composable
private fun PlayerActions(state: PlayerState) {
    val c = MaterialTheme.colorScheme
    val context = LocalContext.current
    val item = state.current
    val isLight = !isSystemInDarkTheme() && ThemeSettings.mode != "dark" && ThemeSettings.mode != "amoled"
    val isAmoled = ThemeSettings.mode == "amoled"
    val signedIn = state.accountState != null
    val like = state.currentLike
    val likes = state.displayLikes
    val dislikes = state.displayDislikes

    val likeActiveColor = if (isLight) Color(0xFFE52D27) else Color(0xFFFF3B5C)

    val actions = buildList {
        add(
            DropletActionSpec(
                icon = if (like == LikeStatus.Like) Icons.Rounded.ThumbUp else Icons.Outlined.ThumbUp,
                label = likes.takeIf { it > 0 }?.let { formatCount(it) } ?: I18n.t("like", "Like"),
                active = like == LikeStatus.Like,
                activeColor = likeActiveColor,
                flourish = Flourish.Pop,
                description = "Like",
                onClick = { state.toggleLike() },
            ),
        )
        add(
            DropletActionSpec(
                icon = if (like == LikeStatus.Dislike) Icons.Rounded.ThumbDown else Icons.Outlined.ThumbDown,
                label = dislikes.takeIf { it >= 0 }?.let { formatCount(it) } ?: I18n.t("dislike", "Dislike"),
                active = like == LikeStatus.Dislike,
                activeColor = null,
                flourish = Flourish.Droop,
                description = "Dislike",
                onClick = { state.toggleDislike() },
            ),
        )
        add(
            DropletActionSpec(
                icon = if (state.inWatchLater) Icons.Rounded.WatchLater else Icons.Outlined.WatchLater,
                label = if (state.inWatchLater) I18n.t("saved", "Saved") else I18n.t("save", "Save"),
                active = state.inWatchLater,
                activeColor = c.primary,
                flourish = Flourish.Drop,
                description = "Save to Watch later",
                onClick = {
                    if (signedIn) state.toggleWatchLater()
                    else state.actionMessage = "Sign in to save videos"
                },
            ),
        )
        if (item != null) {
            add(
                DropletActionSpec(
                    icon = Icons.Rounded.Download,
                    label = if (item.localUri != null) I18n.t("downloaded", "Saved") else I18n.t("download", "Download"),
                    active = item.localUri != null,
                    activeColor = c.primary,
                    flourish = Flourish.Pop,
                    description = "Download video",
                    onClick = {
                        if (item.localUri != null) {
                            state.actionMessage = "Playing from your downloads"
                        } else if (state.isMusicMode) {
                            val queued = Downloads.enqueueMusic(item)
                            state.actionMessage = if (queued) {
                                "Downloading audio: ${item.title}"
                            } else {
                                "Already queued or downloaded"
                            }
                        } else {
                            state.downloadFor = item
                        }
                    },
                ),
            )
            add(
                DropletActionSpec(
                    icon = Icons.Rounded.Share,
                    label = I18n.t("share", "Share"),
                    active = false,
                    activeColor = null,
                    flourish = Flourish.Pop,
                    description = "Share video",
                    onClick = {
                        val url = "https://youtu.be/${item.id}"
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, url)
                        }
                        context.startActivity(Intent.createChooser(intent, item.title))
                    },
                ),
            )
        }
    }

    val slotCount = actions.size
    if (slotCount == 0) return

    val latestActions by rememberUpdatedState(actions)
    val trackHeight = 52.dp
    val dropletHeight = 60.dp
    val dividerColor = if (isLight) Color.Black.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.12f)

    BoxWithConstraints(
        modifier = Modifier
            .padding(top = 12.dp)
            .fillMaxWidth()
            .height(dropletHeight),
        contentAlignment = Alignment.CenterStart,
    ) {
        val density = LocalDensity.current
        val padPx = with(density) { 8.dp.toPx() }
        val slotWidthPx = ((constraints.maxWidth.toFloat() - padPx).coerceAtLeast(1f)) / slotCount
        val dropletHeightPx = with(density) { dropletHeight.toPx() }
        val dropletWidthDp = with(density) { maxOf(dropletHeightPx * 1.06f, slotWidthPx * 1.02f).toDp() }
        val dropletWidthPx = with(density) { dropletWidthDp.toPx() }
        val dropletCenterOffsetPx = (slotWidthPx - dropletWidthPx) / 2f
        val dragTriggerPx = with(density) { 8.dp.toPx() }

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
                    3.dp.toPx() * fraction.sign * EaseOut.transform(abs(fraction))
                }
            }
        }
        val dragTracker = remember { object { var distance = 0f } }

        val dampedDragAnimation = remember(animationScope, slotCount) {
            DampedDragAnimation(
                animationScope = animationScope,
                initialValue = 0f,
                valueRange = 0f..(slotCount - 1).toFloat(),
                visibilityThreshold = 0.001f,
                initialScale = 1f,
                pressedScale = 1.12f,
                onDragStarted = {
                    dragTracker.distance = 0f
                    view.actionBarHaptic(vibrator, 10L, 115)
                },
                onDragStopped = {
                    val targetIndex = targetValue.fastRoundToInt().fastCoerceIn(0, slotCount - 1)
                    animateToValue(targetIndex.toFloat())
                    animationScope.launch {
                        offsetAnimation.animateTo(0f, spring(1f, 320f, 0.5f))
                    }
                    if (dragTracker.distance > dragTriggerPx) {
                        view.actionBarHaptic(vibrator, 14L, 155)
                        latestActions.getOrNull(targetIndex)?.onClick?.invoke()
                    }
                },
                onDrag = { _, dragAmount ->
                    dragTracker.distance += abs(dragAmount.x)
                    val before = targetValue.fastRoundToInt()
                    updateValue(
                        (targetValue + dragAmount.x / slotWidthPx * if (isLtr) 1f else -1f)
                            .fastCoerceIn(0f, (slotCount - 1).toFloat()),
                    )
                    if (targetValue.fastRoundToInt() != before) {
                        view.actionBarHaptic(vibrator, 9L, 120)
                    }
                    animationScope.launch {
                        offsetAnimation.snapTo(offsetAnimation.value + dragAmount.x)
                    }
                },
            )
        }

        LaunchedEffect(item?.id) {
            dampedDragAnimation.animateToValue(0f)
        }

        val activeVisualIndex = dampedDragAnimation.value.fastRoundToInt().fastCoerceIn(0, slotCount - 1)

        // Full-width 3D Frosted Liquid Glass Track (52.dp)
        Box(
            Modifier
                .graphicsLayer { translationX = panelOffset }
                .shadow(
                    elevation = if (isLight) 7.dp else 9.dp,
                    shape = CircleShape,
                    ambientColor = Color.Black.copy(alpha = if (isLight) 0.14f else 0.36f),
                    spotColor = Color.Black.copy(alpha = if (isLight) 0.16f else 0.42f),
                )
                .clip(CircleShape)
                .rainbowFrostedTrack(isLight = isLight, isAmoled = isAmoled)
                .height(trackHeight)
                .fillMaxWidth(),
        )

        // Bulging 3D Convex Rainbow Water-Droplet Lens (60.dp, draggable across all 5 actions)
        Box(
            Modifier
                .padding(horizontal = 4.dp)
                .graphicsLayer {
                    val slotX = if (isLtr) {
                        dampedDragAnimation.value * slotWidthPx
                    } else {
                        (slotCount - 1f - dampedDragAnimation.value) * slotWidthPx
                    }
                    translationX = slotX + dropletCenterOffsetPx + panelOffset
                    scaleX = dampedDragAnimation.scaleX
                    scaleY = dampedDragAnimation.scaleY
                    val velocity = dampedDragAnimation.velocity / 10f
                    scaleX /= 1f - (velocity * 0.65f).fastCoerceIn(-0.18f, 0.18f)
                    scaleY *= 1f - (velocity * 0.22f).fastCoerceIn(-0.18f, 0.18f)
                }
                .shadow(
                    elevation = if (isLight) 8.dp else 10.dp,
                    shape = CircleShape,
                    ambientColor = Color.Black.copy(alpha = if (isLight) 0.18f else 0.42f),
                    spotColor = Color.Black.copy(alpha = if (isLight) 0.22f else 0.48f),
                )
                .clip(CircleShape)
                .rainbowDropletLens(isLight = isLight)
                .height(dropletHeight)
                .width(dropletWidthDp),
        )

        // 5 evenly spaced vertical icon + label action slots (tap OR drag-and-drop droplet onto any slot)
        Row(
            Modifier
                .graphicsLayer { translationX = panelOffset }
                .then(dampedDragAnimation.modifier)
                .height(trackHeight)
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            actions.forEachIndexed { index, action ->
                val isLensHere = index == activeVisualIndex
                val inkColor by animateColorAsState(
                    targetValue = when {
                        action.active && action.activeColor != null -> action.activeColor
                        action.active -> if (isLight) Color(0xFF0E1015) else Color.White
                        isLensHere -> if (isLight) Color(0xFF0E1015) else Color.White
                        isLight -> Color(0xFF1F2430).copy(alpha = 0.88f)
                        else -> Color.White.copy(alpha = 0.86f)
                    },
                    animationSpec = tween(160),
                    label = "actionSlotInk",
                )

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .clickable(
                            interactionSource = null,
                            indication = null,
                            role = Role.Button,
                            onClick = {
                                view.actionBarHaptic(vibrator, 10L, 125)
                                dampedDragAnimation.animateToValue(index.toFloat())
                                action.onClick()
                            },
                        )
                        .graphicsLayer {
                            val s = if (isLensHere) 1.07f else 1f
                            scaleX = s
                            scaleY = s
                        }
                        .padding(horizontal = 2.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    FlourishIcon(
                        icon = action.icon,
                        description = action.description,
                        active = action.active,
                        kind = action.flourish,
                        tint = inkColor,
                        size = 18.dp,
                        sparkColor = action.activeColor ?: c.primary,
                    )
                    BasicText(
                        text = action.label,
                        modifier = Modifier.fillMaxWidth(),
                        style = TextStyle(
                            color = inkColor,
                            fontSize = 10.5.sp,
                            letterSpacing = (-0.15).sp,
                            fontWeight = if (isLensHere || action.active) FontWeight.Bold else FontWeight.SemiBold,
                            textAlign = TextAlign.Center,
                        ),
                        maxLines = 1,
                        softWrap = false,
                        autoSize = TextAutoSize.StepBased(
                            minFontSize = 8.5.sp,
                            maxFontSize = 10.5.sp,
                            stepSize = 0.5.sp,
                        ),
                    )
                }

                if (index < slotCount - 1) {
                    val hideDivider = index == activeVisualIndex || index + 1 == activeVisualIndex
                    Box(
                        Modifier
                            .width(1.dp)
                            .height(20.dp)
                            .background(if (hideDivider) Color.Transparent else dividerColor),
                    )
                }
            }
        }
    }
}

@Composable
private fun ActionMessage(state: PlayerState, modifier: Modifier) {
    val message = state.actionMessage ?: return
    LaunchedEffect(message) {
        kotlinx.coroutines.delay(2_500)
        state.actionMessage = null
    }
    val c = MaterialTheme.colorScheme
    Box(
        modifier
            .clip(CircleShape)
            .background(c.inverseSurface)
            .padding(horizontal = 18.dp, vertical = 11.dp),
    ) { Text(message, color = c.inverseOnSurface, fontWeight = FontWeight.Bold, fontSize = 13.sp) }
}

/** Isolated progress bar so 200ms position ticks never recompose the Liquid Glass mini-player shell. */
@Composable
private fun MiniProgressBar(
    state: PlayerState,
    modifier: Modifier = Modifier,
    trackColor: Color = Color.White.copy(alpha = 0.14f),
    fillBrush: Brush? = null,
    fillColor: Color = Color(0xFFFF0000),
    heightDp: Int = 3,
) {
    val dur = state.durationMs
    val progress = if (dur > 0L) (state.positionMs.toFloat() / dur.toFloat()).coerceIn(0f, 1f) else 0f
    Box(
        modifier
            .fillMaxWidth()
            .height(heightDp.dp)
            .background(trackColor),
    ) {
        Box(
            Modifier
                .fillMaxHeight()
                .fillMaxWidth(progress)
                .then(if (fillBrush != null) Modifier.background(fillBrush) else Modifier.background(fillColor)),
        )
    }
}

@Composable
fun LiquidMiniPlayer(
    state: PlayerState,
    onExpand: () -> Unit,
    modifier: Modifier = Modifier,
    showVideo: Boolean = true,
    backdrop: Backdrop? = null,
) {
    val c = MaterialTheme.colorScheme
    val isDark = isDarkTheme()
    val item = state.current ?: return
    val isAmoled = ThemeSettings.mode == "amoled"
    val shape = RoundedCornerShape(MiniRadius)

    val glassOn = GlassQuality.effectsSupported
    val glassTint = when {
        !glassOn -> if (isAmoled) Color.Black else c.surfaceContainerHigh
        isAmoled -> Color(0xFF000000).copy(alpha = 0.65f)
        isDark -> Color(0xFF16161A).copy(alpha = 0.72f)
        else -> Color(0xFFFFFFFF).copy(alpha = 0.82f)
    }
    val glassBorder = when {
        !glassOn -> c.outlineVariant
        isAmoled -> Color(0xFF333333).copy(alpha = 0.7f)
        isDark -> Color(0xFFFFFFFF).copy(alpha = 0.16f)
        else -> Color(0xFFFFFFFF).copy(alpha = 0.90f)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(MiniHeight)
            .pressable(pressedScale = 0.98f, onClick = onExpand)
            .shadow(
                elevation = if (isAmoled) 0.dp else if (isDark) 12.dp else 10.dp,
                shape = shape,
                ambientColor = Color.Black.copy(alpha = if (isDark) 0.35f else 0.14f),
                spotColor = Color.Black.copy(alpha = if (isDark) 0.45f else 0.20f),
            )
            .then(
                if (backdrop != null && glassOn) {
                    Modifier.drawBackdrop(
                        backdrop = backdrop,
                        shape = { shape },
                        effects = {
                            vibrancy()
                            blur(12f.dp.toPx())
                            lens(12f.dp.toPx(), 12f.dp.toPx(), chromaticAberration = false)
                        },
                        onDrawSurface = { drawRect(glassTint) },
                    )
                } else {
                    Modifier.background(glassTint)
                }
            )
            .border(1.dp, glassBorder, shape)
            .clip(shape)
    ) {
        if (state.isMusicMode) {
            BitChordMiniDetails(state = state, interactive = true)
        } else {
            Row(
                Modifier.fillMaxSize().padding(start = MiniThumbStart, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier
                        .size(width = MiniThumbWidth, height = MiniThumbHeight)
                        .clip(RoundedCornerShape(MiniThumbRadius))
                        .background(Color.Black),
                ) {
                    Thumbnail(item.thumbnail, Modifier.fillMaxSize(), radius = 0, videoId = item.id)
                    if (showVideo && !AudioOnly.enabled) {
                        Box(Modifier.fillMaxSize().aspectFit(state.stageAspect, cover = true)) {
                            LocalVideoSurface.current(Modifier.fillMaxSize().aspectFit(state.videoAspect))
                        }
                    }
                }
                Spacer(Modifier.width(11.dp))
                MiniDetails(state, interactive = true)
            }
        }
    }
}

@Composable
fun MiniPlayer(
    state: PlayerState,
    onExpand: () -> Unit,
    modifier: Modifier = Modifier,
    showVideo: Boolean = true,
) {
    val c = MaterialTheme.colorScheme
    val item = state.current ?: return
    val shape = RoundedCornerShape(12.dp)

    var miniControlsVisible by remember { mutableStateOf(true) }
    var touchedAt by remember { mutableLongStateOf(0L) }
    fun touched() { touchedAt = System.currentTimeMillis() }

    LaunchedEffect(miniControlsVisible, state.isPlaying, touchedAt) {
        if (miniControlsVisible && state.isPlaying) {
            delay(3000)
            miniControlsVisible = false
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f)
            .pressable(
                pressedScale = 0.99f,
                onClick = {
                    if (!miniControlsVisible) {
                        miniControlsVisible = true
                        touched()
                    } else {
                        onExpand()
                    }
                },
            )
            .shadow(16.dp, shape, ambientColor = Color.Black.copy(alpha = 0.20f), spotColor = Color.Black.copy(alpha = 0.28f))
            .border(1.dp, c.outlineVariant.copy(alpha = 0.25f), shape)
            .clip(shape)
            .background(Color.Black),
    ) {
        if (showVideo && !AudioOnly.enabled) {
            Thumbnail(item.thumbnail, Modifier.fillMaxSize(), radius = 0)
            Box(Modifier.fillMaxSize().aspectFit(state.stageAspect, cover = true)) {
                LocalVideoSurface.current(Modifier.fillMaxSize().aspectFit(state.videoAspect))
            }
        } else {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Brush.linearGradient(listOf(c.surfaceContainerHigh, c.surface))),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.MusicNote,
                    contentDescription = null,
                    tint = c.onSurfaceVariant.copy(alpha = 0.82f),
                    modifier = Modifier.size(34.dp),
                )
            }
        }

        AnimatedVisibility(
            visible = miniControlsVisible || state.isBuffering || !state.isPlaying,
            enter = fadeIn(tween(200)),
            exit = fadeOut(tween(250)),
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(Modifier.fillMaxSize()) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Black.copy(alpha = 0.55f), Color.Transparent, Color.Black.copy(alpha = 0.40f)),
                            ),
                        ),
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(start = 6.dp, top = 6.dp)
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.65f))
                        .pressable(onClick = {
                            touched()
                            state.togglePlay()
                        }),
                    contentAlignment = Alignment.Center,
                ) {
                    if (state.isBuffering) {
                        CircularProgressIndicator(
                            color = Color.White,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(14.dp),
                        )
                    } else {
                        Icon(
                            imageVector = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (state.isPlaying) "Pause" else "Play",
                            tint = Color.White,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(end = 6.dp, top = 6.dp)
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.65f))
                        .pressable(onClick = {
                            touched()
                            state.close()
                        }),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close player",
                        tint = Color.White,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }

        MiniProgressBar(
            state = state,
            modifier = Modifier.align(Alignment.BottomStart),
            trackColor = Color.White.copy(alpha = 0.38f),
            fillColor = Color(0xFFFF0000),
            heightDp = 2,
        )
    }
}

@Composable
private fun RowScope.MiniDetails(state: PlayerState, interactive: Boolean) {
    val c = MaterialTheme.colorScheme
    val item = state.current ?: return
    Box(Modifier.weight(1f).fillMaxHeight()) {
        Row(
            Modifier.fillMaxSize().padding(bottom = 3.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    item.title,
                    fontSize = 13.5.sp,
                    lineHeight = 17.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    item.channel,
                    fontSize = 11.sp,
                    lineHeight = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = c.onSurfaceVariant.copy(alpha = 0.9f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(2.dp))

            Box(
                Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .pressable(enabled = interactive, onClick = state::togglePlay),
                contentAlignment = Alignment.Center
            ) {
                if (state.isBuffering) {
                    CircularProgressIndicator(
                        color = c.onSurface,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(20.dp)
                    )
                } else {
                    Icon(
                        imageVector = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (state.isPlaying) "Pause" else "Play",
                        tint = c.onSurface,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }

            Box(
                Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .pressable(enabled = interactive, onClick = state::close),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Rounded.Close,
                    "Close",
                    tint = c.onSurfaceVariant,
                    modifier = Modifier.size(21.dp)
                )
            }
        }

        MiniProgressBar(
            state = state,
            modifier = Modifier.align(Alignment.BottomStart),
            trackColor = c.onSurface.copy(alpha = 0.1f),
            fillBrush = Brush.horizontalGradient(listOf(Color(0xFFFF2D55), Color(0xFFFF0000))),
            heightDp = 3,
        )
    }
}

@Composable
private fun MorphingMiniDetails(state: PlayerState, morph: PlayerMorph) {
    val g = morph.geometry ?: return
    Row(
        Modifier
            .layout { measurable, _ ->
                val p = morph.progress.value
                val gap = 12.dp.toPx()
                val f = g.videoFrame(g.stage.size, p)
                val start = g.stage.left + f.offset.x + f.scale * f.window.right + gap
                val videoCenterY = g.stage.top + f.offset.y + f.scale * f.window.center.y
                val frameRight = lerpF(g.miniCard.right, g.screen.width, p)
                val width = (frameRight - 8.dp.toPx() - start).coerceAtLeast(0f).toInt()
                val height = MiniHeight.roundToPx()
                val placeable = measurable.measure(androidx.compose.ui.unit.Constraints.fixed(width, height))
                layout(width, height) {
                    placeable.placeRelative(start.toInt(), (videoCenterY - height / 2f).toInt())
                }
            }
            .graphicsLayer { alpha = 1f - ramp(morph.progress.value, 0f, 0.3f) },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (state.isMusicMode) {
            Box(Modifier.fillMaxSize()) {
                BitChordMiniDetails(state, interactive = false)
            }
        } else {
            MiniDetails(state, interactive = false)
        }
    }
}

@Composable
fun BitChordMusicPlayer(
    state: PlayerState,
    onCollapse: () -> Unit,
    dominantColor: Color,
    top: androidx.compose.ui.unit.Dp,
    bottom: androidx.compose.ui.unit.Dp,
) {
    val c = MaterialTheme.colorScheme
    val item = state.current ?: return
    val context = LocalContext.current
    var showTrackMenu by remember(item.id) { mutableStateOf(false) }
    var showLyrics by remember(item.id) { mutableStateOf(false) }
    var lyrics by remember(item.id) { mutableStateOf<LyricsDoc?>(null) }
    var lyricsLoading by remember(item.id) { mutableStateOf(false) }
    var englishScript by remember(item.id) { mutableStateOf(false) }

    LaunchedEffect(item.id, showLyrics) {
        if (showLyrics && lyrics == null && !lyricsLoading) {
            lyricsLoading = true
            lyrics = runCatching {
                InnerTube.musicLyrics(item.id, item.title, item.channel, item.durationSec)
            }.getOrNull()
            lyricsLoading = false
        }
    }
    val albumScale by animateFloatAsState(
        targetValue = if (state.isPlaying) 1.0f else 0.92f,
        animationSpec = spring(dampingRatio = 0.7f, stiffness = 400f),
        label = "album_scale",
    )

    Box(
        Modifier
            .fillMaxSize()
            .background(c.surface),
    ) {
        AsyncImage(
            model = highResMusicThumbnail(item.thumbnail) ?: sharpenFeedThumbnail(null, item.id),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .blur(72.dp)
                .graphicsLayer {
                    alpha = 0.42f
                    scaleX = 1.35f
                    scaleY = 1.35f
                },
        )
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            dominantColor.copy(alpha = 0.52f),
                            c.surface.copy(alpha = 0.78f),
                            c.surface,
                        ),
                    ),
                ),
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = top, bottom = bottom + 16.dp)
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onCollapse) {
                    Icon(
                        Icons.Rounded.KeyboardArrowDown,
                        contentDescription = "Collapse",
                        tint = c.onSurface,
                        modifier = Modifier.size(32.dp),
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        "YTX MUSIC",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.2.sp,
                        color = c.onSurfaceVariant.copy(alpha = 0.85f),
                    )
                    Text(
                        "Now Playing",
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = c.onSurface,
                    )
                }
                IconButton(onClick = { showTrackMenu = true }) {
                    Icon(
                        Icons.Rounded.MoreVert,
                        contentDescription = "Options",
                        tint = c.onSurface,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }

            Spacer(Modifier.weight(if (showLyrics) 0.12f else 0.5f))

            if (showLyrics) {
                MusicLyricsPanel(
                    lyrics = lyrics,
                    loading = lyricsLoading,
                    positionMs = state.positionMs,
                    englishScript = englishScript,
                    onToggleEnglish = { englishScript = !englishScript },
                    onSeek = { state.seekTo(it) },
                    onDismiss = { showLyrics = false },
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(if (showLyrics) 7f else 3.5f),
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.92f)
                        .aspectRatio(1f)
                        .graphicsLayer {
                            scaleX = albumScale
                            scaleY = albumScale
                        }
                        .shadow(
                            elevation = 30.dp,
                            shape = RoundedCornerShape(28.dp),
                            ambientColor = dominantColor.copy(alpha = 0.55f),
                            spotColor = Color.Black.copy(alpha = 0.7f),
                        )
                        .clip(RoundedCornerShape(28.dp))
                        .background(c.surfaceContainerHighest)
                        .border(
                            width = 1.dp,
                            brush = Brush.linearGradient(
                                listOf(
                                    Color.White.copy(alpha = 0.22f),
                                    Color.Transparent,
                                    Color.White.copy(alpha = 0.06f),
                                ),
                            ),
                            shape = RoundedCornerShape(28.dp),
                        ),
                ) {
                    AsyncImage(
                        model = highResMusicThumbnail(item.thumbnail) ?: sharpenFeedThumbnail(null, item.id),
                        contentDescription = item.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }

            Spacer(Modifier.weight(if (showLyrics) 0.12f else 0.5f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        item.title,
                        fontFamily = RoundedHeavy,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 22.sp,
                        color = c.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        item.channel,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Medium,
                        color = c.onSurfaceVariant.copy(alpha = 0.85f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.width(12.dp))
                val liked = state.accountState?.like == LikeStatus.Like
                IconButton(onClick = state::toggleLike) {
                    Icon(
                        if (liked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = "Like",
                        tint = if (liked) Color(0xFFFF2D55) else c.onSurfaceVariant,
                        modifier = Modifier.size(28.dp),
                    )
                }
            }

            Spacer(Modifier.height(16.dp))

            val duration = state.durationMs.coerceAtLeast(1L)
            val currentPos = state.positionMs.coerceIn(0L, duration)
            var dragPos by remember { mutableStateOf<Float?>(null) }
            val sliderValue = dragPos ?: (currentPos.toFloat() / duration.toFloat())

            Slider(
                value = sliderValue.coerceIn(0f, 1f),
                onValueChange = { dragPos = it },
                onValueChangeFinished = {
                    dragPos?.let {
                        state.seekTo((it * duration).toLong())
                    }
                    dragPos = null
                },
                colors = SliderDefaults.colors(
                    thumbColor = c.onSurface,
                    activeTrackColor = c.onSurface,
                    inactiveTrackColor = c.onSurface.copy(alpha = 0.2f),
                ),
                modifier = Modifier.fillMaxWidth(),
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    formatDuration((dragPos?.let { (it * duration).toLong() } ?: currentPos)),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = c.onSurfaceVariant.copy(alpha = 0.75f),
                )
                Text(
                    formatDuration(duration),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = c.onSurfaceVariant.copy(alpha = 0.75f),
                )
            }

            Spacer(Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = state::toggleShuffle,
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        Icons.Rounded.Shuffle,
                        contentDescription = "Shuffle",
                        tint = if (state.shuffleEnabled) c.primary else c.onSurfaceVariant.copy(alpha = 0.7f),
                        modifier = Modifier.size(24.dp),
                    )
                }

                IconButton(
                    onClick = state::skipPrevious,
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        Icons.Rounded.SkipPrevious,
                        contentDescription = "Previous",
                        tint = c.onSurface,
                        modifier = Modifier.size(36.dp),
                    )
                }

                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(CircleShape)
                        .background(c.onSurface)
                        .pressable(pressedScale = 0.92f, onClick = state::togglePlay),
                    contentAlignment = Alignment.Center,
                ) {
                    if (state.isBuffering) {
                        CircularProgressIndicator(
                            color = c.surface,
                            strokeWidth = 3.dp,
                            modifier = Modifier.size(32.dp),
                        )
                    } else {
                        Icon(
                            if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (state.isPlaying) "Pause" else "Play",
                            tint = c.surface,
                            modifier = Modifier.size(40.dp),
                        )
                    }
                }

                IconButton(
                    onClick = state::skipNext,
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        Icons.Rounded.SkipNext,
                        contentDescription = "Next",
                        tint = c.onSurface,
                        modifier = Modifier.size(36.dp),
                    )
                }

                IconButton(
                    onClick = state::toggleLoop,
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        if (state.loopEnabled) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                        contentDescription = "Repeat",
                        tint = if (state.loopEnabled) c.primary else c.onSurfaceVariant.copy(alpha = 0.7f),
                        modifier = Modifier.size(24.dp),
                    )
                }
            }

            if (!showLyrics) {
                Spacer(Modifier.height(16.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(c.onSurface.copy(alpha = 0.08f))
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                    ) {
                        Text(
                            "HQ AUDIO · 256 KBPS AAC",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.8.sp,
                            color = c.onSurfaceVariant,
                        )
                    }

                    IconButton(
                        onClick = { showLyrics = !showLyrics },
                        modifier = Modifier.size(40.dp),
                    ) {
                        Icon(
                            Icons.Rounded.Lyrics,
                            contentDescription = "Lyrics",
                            tint = if (showLyrics) c.primary else c.onSurfaceVariant.copy(alpha = 0.7f),
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
            }
        }
    }

    if (showTrackMenu) {
        MusicTrackOptionsSheet(
            track = item,
            onPlayNext = { state.playNextMusic(item) },
            onDownloadAudio = {
                val queued = Downloads.enqueueMusic(item)
                Toast.makeText(
                    context,
                    if (queued) "Downloading audio: ${item.title}" else "Already queued or downloaded",
                    Toast.LENGTH_SHORT,
                ).show()
            },
            onShare = {
                val send = Intent(Intent.ACTION_SEND)
                    .setType("text/plain")
                    .putExtra(Intent.EXTRA_TEXT, "https://youtu.be/${item.id}")
                context.startActivity(Intent.createChooser(send, item.title))
            },
            onDismiss = { showTrackMenu = false },
        )
    }
}

@Composable
private fun MusicLyricsPanel(
    lyrics: LyricsDoc?,
    loading: Boolean,
    positionMs: Long,
    englishScript: Boolean,
    onToggleEnglish: () -> Unit,
    onSeek: (Long) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = MaterialTheme.colorScheme
    var entered by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { entered = true }
    val entrance by animateFloatAsState(
        targetValue = if (entered) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.82f, stiffness = 330f),
        label = "lyrics-entrance",
    )
    Box(
        modifier = modifier
            .graphicsLayer {
                alpha = entrance
                val s = 0.95f + 0.05f * entrance
                scaleX = s
                scaleY = s
                translationY = (1f - entrance) * 22.dp.toPx()
            }
            .clip(RoundedCornerShape(24.dp))
            .background(
                if (GlassQuality.effectsSupported) c.surfaceContainerHigh.copy(alpha = 0.8f)
                else c.surfaceContainerHigh,
            )
            .padding(start = 16.dp, end = 10.dp, top = 14.dp, bottom = 8.dp),
    ) {
        Column(Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(end = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "LYRICS",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = c.primary,
                    letterSpacing = 1.sp,
                )
                Spacer(Modifier.weight(1f))
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(
                            if (englishScript) c.primary.copy(alpha = 0.18f)
                            else c.onSurface.copy(alpha = 0.06f),
                        )
                        .pressable(onClick = onToggleEnglish)
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Rounded.Translate,
                        contentDescription = "Show lyrics in English letters",
                        tint = if (englishScript) c.primary else c.onSurfaceVariant,
                        modifier = Modifier.size(15.dp),
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        "EN",
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (englishScript) c.primary else c.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.width(4.dp))
                Box(
                    Modifier.size(30.dp).clip(CircleShape).pressable(onClick = onDismiss),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = "Close lyrics",
                        tint = c.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            Spacer(Modifier.height(8.dp))

            when {
                loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = c.primary, strokeWidth = 2.dp)
                }
                lyrics == null || lyrics.lines.isEmpty() -> Box(
                    Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "No lyrics available for this song.",
                        color = c.onSurfaceVariant,
                        fontSize = 14.sp,
                        textAlign = TextAlign.Center,
                    )
                }
                lyrics.synced -> SyncedLyrics(
                    lyrics = lyrics,
                    positionMs = positionMs,
                    englishScript = englishScript,
                    onSeek = onSeek,
                )
                else -> Column(
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(end = 8.dp),
                ) {
                    Text(
                        if (englishScript) lyrics.lines.joinToString("\n") { transliterate(it.text) } else lyrics.plain,
                        fontSize = 16.sp,
                        lineHeight = 27.sp,
                        fontWeight = FontWeight.Medium,
                        color = c.onSurface.copy(alpha = 0.92f),
                    )
                }
            }
        }
    }
}

@Composable
private fun SyncedLyrics(
    lyrics: LyricsDoc,
    positionMs: Long,
    englishScript: Boolean,
    onSeek: (Long) -> Unit,
) {
    val c = MaterialTheme.colorScheme
    val lines = remember(lyrics, englishScript) {
        lyrics.lines.map { if (englishScript) it.copy(text = transliterate(it.text)) else it }
    }
    val current = lines.indexOfLast { it.timeMs in 0..positionMs }
    val listState = rememberLazyListState()
    val dragged by listState.interactionSource.collectIsDraggedAsState()

    LaunchedEffect(current, dragged) {
        if (current < 0 || dragged) return@LaunchedEffect
        val info = listState.layoutInfo
        val center = (info.viewportStartOffset + info.viewportEndOffset) / 2f
        val visible = info.visibleItemsInfo.firstOrNull { it.index == current }
        if (visible != null) {
            val delta = visible.offset + visible.size / 2f - center
            if (abs(delta) > 1f) {
                listState.animateScrollBy(
                    delta,
                    spring(dampingRatio = 0.9f, stiffness = 210f),
                )
            }
        } else {
            listState.scrollToItem(current)
            val settled = listState.layoutInfo
            val item = settled.visibleItemsInfo.firstOrNull { it.index == current }
            if (item != null) {
                val mid = (settled.viewportStartOffset + settled.viewportEndOffset) / 2f
                listState.animateScrollBy(
                    item.offset + item.size / 2f - mid,
                    spring(dampingRatio = 0.9f, stiffness = 210f),
                )
            }
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize().padding(end = 8.dp)) {
        val edge = (maxHeight / 2 - 16.dp).coerceAtLeast(20.dp)
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(vertical = edge),
        ) {
            itemsIndexed(lines, key = { i, line -> "$i-${line.timeMs}" }) { index, line ->
                val active = index == current
                val activation by animateFloatAsState(
                    targetValue = if (active) 1f else 0f,
                    animationSpec = spring(dampingRatio = 0.62f, stiffness = 430f),
                    label = "lyric-line",
                )
                val resting = when {
                    index < current -> 0.7f
                    else -> 0.58f
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) { if (line.timeMs >= 0) onSeek(line.timeMs) }
                        .padding(vertical = 7.dp),
                ) {
                    Text(
                        text = line.text,
                        color = lerpColor(
                            c.onSurfaceVariant.copy(alpha = resting),
                            c.onSurface,
                            activation,
                        ),
                        fontSize = 17.sp,
                        lineHeight = 24.sp,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold,
                        modifier = Modifier
                            .fillMaxWidth()
                            .graphicsLayer {
                                val scale = 0.95f + 0.11f * activation
                                scaleX = scale
                                scaleY = scale
                                transformOrigin = TransformOrigin(0f, 0.5f)
                                alpha = 0.8f + 0.2f * activation
                            },
                    )
                }
            }
        }
    }
}

private fun transliterate(text: String): String {
    if (text.isBlank()) return text
    if (Build.VERSION.SDK_INT < 29) return text
    return runCatching {
        android.icu.text.Transliterator.getInstance("Any-Latin; Latin-ASCII").transliterate(text)
    }.getOrDefault(text)
}

@Composable
private fun androidx.compose.foundation.layout.BoxScope.BitChordMiniDetails(
    state: PlayerState,
    interactive: Boolean,
) {
    val c = MaterialTheme.colorScheme
    val item = state.current ?: return
    val buttonBg = c.onSurface.copy(alpha = 0.08f)
    Row(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(46.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(c.surfaceContainerHighest),
        ) {
            Thumbnail(highResMusicThumbnail(item.thumbnail), Modifier.fillMaxSize(), radius = 10, videoId = item.id)
        }
        Spacer(Modifier.width(12.dp))

        Column(Modifier.weight(1f)) {
            Text(
                item.title,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = c.onSurface,
            )
            Text(
                item.channel,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium,
                color = c.onSurfaceVariant.copy(alpha = 0.8f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(6.dp))

        Box(
            Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(buttonBg)
                .pressable(enabled = interactive, onClick = state::togglePlay),
            contentAlignment = Alignment.Center,
        ) {
            if (state.isBuffering) {
                CircularProgressIndicator(
                    color = c.onSurface,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(18.dp),
                )
            } else {
                Icon(
                    imageVector = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (state.isPlaying) "Pause" else "Play",
                    tint = c.onSurface,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
        Spacer(Modifier.width(6.dp))

        Box(
            Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(buttonBg)
                .pressable(enabled = interactive, onClick = state::skipNext),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Rounded.SkipNext,
                contentDescription = "Next",
                tint = c.onSurface,
                modifier = Modifier.size(22.dp),
            )
        }
        Spacer(Modifier.width(6.dp))

        Box(
            Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(buttonBg)
                .pressable(enabled = interactive, onClick = state::close),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Rounded.Close,
                contentDescription = "Close",
                tint = c.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
        }
    }

    MiniProgressBar(
        state = state,
        modifier = Modifier.align(Alignment.BottomStart),
        trackColor = Color.Transparent,
        fillColor = c.primary,
        heightDp = 2,
    )
}

@Composable
private fun VideoDetailsBlock(
    state: PlayerState,
    item: VideoItem,
    details: VideoDetails?,
    c: androidx.compose.material3.ColorScheme,
    descriptionOpen: Boolean,
    onToggleDescription: () -> Unit,
    isLiveStream: Boolean,
) {
    val isLight = !isSystemInDarkTheme() && ThemeSettings.mode != "dark" && ThemeSettings.mode != "amoled"
    val stats = remember(item.views, item.uploaded, details?.likes) {
        listOfNotNull(
            item.views.takeIf { it >= 0 }?.let { "${formatCount(it)} views" },
            item.uploaded?.ifBlank { null },
            details?.likes?.takeIf { it > 0 }?.let { "${formatCount(it)} likes" },
        ).joinToString(" · ")
    }
    Column(Modifier.padding(horizontal = 20.dp)) {
        Spacer(Modifier.height(18.dp))
        Text(
            item.title,
            fontFamily = RoundedHeavy,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 18.sp,
            lineHeight = 22.sp,
            letterSpacing = (-0.4).sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(6.dp))
        val hasDescription = !details?.description.isNullOrBlank()
        Row(
            modifier = if (hasDescription) Modifier.pressable(pressedScale = 0.98f) { onToggleDescription() } else Modifier,
        ) {
            Text(stats, color = c.onSurfaceVariant, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            if (hasDescription) {
                Text(
                    if (descriptionOpen) "  less" else "  …more",
                    color = c.onSurface,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.ExtraBold,
                )
            }
        }
        if (descriptionOpen && details != null) {
            Text(
                details.description,
                modifier = Modifier.padding(top = 10.dp),
                color = c.onSurfaceVariant,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.Medium,
            )
        }
        Spacer(Modifier.height(16.dp))
        // Design 26: Dual Bubble Split (3D Water-Droplet Avatar + Clean Channel Info + 3D Ruby-Red Glass Subscribe Pill)
        Row(verticalAlignment = Alignment.CenterVertically) {
            val openChannel = LocalChannelOpener.current
            val channelUrl = details?.item?.channelUrl ?: item.channelUrl

            Row(
                Modifier.weight(1f).pressable(enabled = channelUrl != null, pressedScale = 0.97f) { channelUrl?.let(openChannel) },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(54.dp)
                        .shadow(
                            elevation = if (isLight) 7.dp else 9.dp,
                            shape = CircleShape,
                            ambientColor = Color.Black.copy(alpha = if (isLight) 0.16f else 0.42f),
                            spotColor = Color.Black.copy(alpha = if (isLight) 0.20f else 0.48f),
                        )
                        .clip(CircleShape)
                        .dualBubbleAvatarRing(isLight = isLight),
                    contentAlignment = Alignment.Center,
                ) {
                    ChannelAvatar(details?.item?.avatar ?: item.avatar, item.channel, size = 40)
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(item.channel, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    details?.subscribers?.takeIf { it > 0 }?.let {
                        Text("${formatCount(it)} subscribers", color = c.onSurfaceVariant, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            Spacer(Modifier.width(8.dp))
            state.accountState?.subscribed?.let { subscribed ->
                SubscribeButton(subscribed, onClick = state::toggleSubscribe)
            }
        }
        PlayerActions(state)
        QueueCard(state, onOpen = { state.sheet = PlayerSheet.Queue })
        CommentsCard(
            state.comments,
            onOpen = { state.sheet = PlayerSheet.Comments },
            live = isLiveStream,
        )
    }
}
