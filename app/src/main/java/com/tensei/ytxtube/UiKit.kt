package com.tensei.ytxtube

import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.mandatorySystemGestures
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.size.Precision
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

class LobedShape(private val lobes: Int, private val depth: Float) : Shape {
    private var cachedSize: Size = Size.Unspecified
    private var cachedOutline: Outline? = null

    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        if (size.width < 1f || size.height < 1f) {
            return Outline.Rectangle(Rect.Zero)
        }
        if (size == cachedSize) {
            cachedOutline?.let { return it }
        }
        val path = Path()
        val cx = size.width / 2f
        val cy = size.height / 2f
        val steps = 120
        for (i in 0..steps) {
            val t = (i.toFloat() / steps) * 2f * PI.toFloat()
            val r = 1f - depth + depth * cos(lobes * t)
            val x = cx + cx * r * cos(t)
            val y = cy + cy * r * sin(t)
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        return Outline.Generic(path).also {
            cachedSize = size
            cachedOutline = it
        }
    }
}

val CookieShape = LobedShape(lobes = 9, depth = 0.075f)
val SunnyShape = LobedShape(lobes = 8, depth = 0.05f)

private val ScreenHeaderHorizontal = 16.dp

private object EntranceSeenCache {
    private val seen = LinkedHashSet<Any>()

    @Synchronized
    fun markAndCheckFirst(key: Any): Boolean {
        if (key in seen) return false
        seen.add(key)
        while (seen.size > 300) {
            val first = seen.firstOrNull() ?: break
            seen.remove(first)
        }
        return true
    }
}

/** One-time GPU-only smooth entrance animation for feed & channel cards (never re-runs on scroll-back). */
fun Modifier.smoothItemEntrance(
    key: Any,
    liftDp: Float = 14f,
    durationMs: Int = 220,
): Modifier = composed {
    val shouldAnimate = remember(key) { EntranceSeenCache.markAndCheckFirst(key) }
    if (!shouldAnimate) return@composed this
    val progress = remember(key) { Animatable(0f) }
    LaunchedEffect(key) {
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = durationMs, easing = FastOutSlowInEasing),
        )
    }
    this.graphicsLayer {
        val p = progress.value
        if (p < 1f) {
            alpha = p
            translationY = (1f - p) * liftDp * density
            val s = 0.98f + 0.02f * p
            scaleX = s
            scaleY = s
        }
    }
}

/** GPU-cached 3D Convex Water Droplet Lens for circular header buttons (Search, Profile, Back). */
internal fun Modifier.waterDropletCircle(isLightTheme: Boolean): Modifier = drawWithCache {
    if (size.width < 1f || size.height < 1f) {
        return@drawWithCache onDrawBehind {}
    }
    val radius = size.height / 2f
    val corner = CornerRadius(radius, radius)
    val minDim = size.minDimension.coerceAtLeast(1f)

    val clearWaterBody = Brush.radialGradient(
        0.00f to Color.White.copy(alpha = if (isLightTheme) 0.28f else 0.14f),
        0.58f to Color.White.copy(alpha = if (isLightTheme) 0.18f else 0.08f),
        0.84f to Color(0xFF5A6B82).copy(alpha = if (isLightTheme) 0.28f else 0.38f),
        1.00f to Color(0xFF2B3545).copy(alpha = if (isLightTheme) 0.46f else 0.60f),
        center = Offset(size.width * 0.50f, size.height * 0.48f),
        radius = (size.maxDimension * 0.54f).coerceAtLeast(1f),
    )

    val topLeftGlow = Brush.radialGradient(
        colors = listOf(
            Color.White.copy(alpha = if (isLightTheme) 0.92f else 0.62f),
            Color.White.copy(alpha = if (isLightTheme) 0.26f else 0.12f),
            Color.Transparent,
        ),
        center = Offset(size.width * 0.30f, size.height * 0.24f),
        radius = (minDim * 0.52f).coerceAtLeast(1f),
    )

    val bottomCausticGlow = Brush.radialGradient(
        colors = listOf(
            Color.White.copy(alpha = if (isLightTheme) 0.76f else 0.42f),
            Color(0xFFB8D8FF).copy(alpha = if (isLightTheme) 0.26f else 0.14f),
            Color.Transparent,
        ),
        center = Offset(size.width * 0.54f, size.height * 0.84f),
        radius = (minDim * 0.45f).coerceAtLeast(1f),
    )

    val outerRimBrush = Brush.verticalGradient(
        0.0f to Color.White.copy(alpha = if (isLightTheme) 0.98f else 0.78f),
        0.48f to Color(0xFF6B7B92).copy(alpha = if (isLightTheme) 0.48f else 0.34f),
        1.0f to Color.White.copy(alpha = if (isLightTheme) 0.94f else 0.64f),
    )

    val topCrescentBrush = Brush.linearGradient(
        colors = listOf(
            Color.White.copy(alpha = if (isLightTheme) 0.98f else 0.85f),
            Color.White.copy(alpha = 0.0f),
        ),
        start = Offset(size.width * 0.16f, size.height * 0.14f),
        end = Offset(size.width * 0.72f, size.height * 0.52f),
    )

    val bottomCrescentBrush = Brush.linearGradient(
        colors = listOf(
            Color.White.copy(alpha = 0.0f),
            Color.White.copy(alpha = if (isLightTheme) 0.92f else 0.60f),
            Color.White.copy(alpha = 0.0f),
        ),
        start = Offset(size.width * 0.22f, size.height * 0.86f),
        end = Offset(size.width * 0.78f, size.height * 0.86f),
    )

    val outerStrokePx = 1.3.dp.toPx()
    val crescentStrokePx = 1.9.dp.toPx()
    val insetPx = 2.8.dp.toPx()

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

@Composable
fun ScreenHeader(
    title: String,
    brandMark: Boolean = false,
    actions: @Composable () -> Unit = {},
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = ScreenHeaderHorizontal, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (brandMark) {
            BrandMark()
            Spacer(Modifier.width(9.dp))
        }
        Text(
            text = title,
            modifier = Modifier.weight(1f),
            fontFamily = RoundedHeavy,
            fontWeight = FontWeight.Bold,
            fontSize = 22.sp,
            letterSpacing = (-0.5).sp,
            maxLines = 1,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { actions() }
    }
}

@Composable
fun BackScreenHeader(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = ScreenHeaderHorizontal, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CircleAction(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onBack)
        Spacer(Modifier.width(10.dp))
        content()
    }
}

@Composable
fun BrandMark() {
    Canvas(modifier = Modifier.size(width = 34.dp, height = 25.dp)) {
        val w = size.width
        val h = size.height
        if (w < 4f || h < 4f) return@Canvas
        val corner = CornerRadius(7.5.dp.toPx(), 7.5.dp.toPx())
        val pad = 1.6.dp.toPx()
        val rectTopLeft = Offset(pad, pad)
        val rectSize = Size((w - pad * 2f).coerceAtLeast(1f), (h - pad * 2f).coerceAtLeast(1f))

        drawRoundRect(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0xFFFF1744).copy(alpha = 0.55f),
                    Color(0xFFFF0033).copy(alpha = 0.20f),
                    Color.Transparent,
                ),
                center = Offset(w * 0.5f, h * 0.5f),
                radius = (w * 0.65f).coerceAtLeast(1f),
            ),
            topLeft = Offset.Zero,
            size = size,
            cornerRadius = CornerRadius(9.dp.toPx(), 9.dp.toPx()),
        )

        drawRoundRect(
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color(0xFF1F0911),
                    Color(0xFF0E0509),
                )
            ),
            topLeft = rectTopLeft,
            size = rectSize,
            cornerRadius = corner,
        )

        drawRoundRect(
            color = Color(0xFFFF1744).copy(alpha = 0.50f),
            topLeft = rectTopLeft,
            size = rectSize,
            cornerRadius = corner,
            style = Stroke(width = 3.2.dp.toPx()),
        )

        drawRoundRect(
            brush = Brush.linearGradient(
                colors = listOf(
                    Color(0xFFFF3B62),
                    Color(0xFFFF0033),
                    Color(0xFFFF5277),
                )
            ),
            topLeft = rectTopLeft,
            size = rectSize,
            cornerRadius = corner,
            style = Stroke(width = 1.65.dp.toPx()),
        )

        val cx = w * 0.52f
        val cy = h * 0.50f
        val triHalfH = h * 0.22f
        val triLeftX = cx - w * 0.11f
        val triRightX = cx + w * 0.13f

        val playPath = Path().apply {
            moveTo(triLeftX, cy - triHalfH)
            lineTo(triRightX, cy)
            lineTo(triLeftX, cy + triHalfH)
            close()
        }

        drawPath(
            path = playPath,
            color = Color(0xFF40C4FF).copy(alpha = 0.52f),
            style = Stroke(
                width = 3.4.dp.toPx(),
                cap = StrokeCap.Round,
                join = StrokeJoin.Round,
            ),
        )

        drawPath(
            path = playPath,
            color = Color.White,
            style = Stroke(
                width = 1.75.dp.toPx(),
                cap = StrokeCap.Round,
                join = StrokeJoin.Round,
            ),
        )
    }
}

@Composable
fun CircleAction(icon: ImageVector, contentDescription: String, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val isLight = !isSystemInDarkTheme() && ThemeSettings.mode != "dark" && ThemeSettings.mode != "amoled"
    Box(
        modifier = Modifier
            .size(40.dp)
            .pressable(onClick = onClick)
            .shadow(
                elevation = if (isLight) 4.dp else 5.dp,
                shape = CircleShape,
                ambientColor = Color.Black.copy(alpha = 0.22f),
                spotColor = Color.Black.copy(alpha = 0.22f),
            )
            .clip(CircleShape)
            .background(
                if (isLight) Color(0xFFE6ECF5).copy(alpha = 0.78f)
                else Color(0xFF1C212B).copy(alpha = 0.72f)
            )
            .waterDropletCircle(isLight),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription, tint = c.onSurface, modifier = Modifier.size(20.dp))
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        modifier = modifier.padding(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 10.dp),
        fontFamily = RoundedHeavy,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 21.sp,
        letterSpacing = (-0.6).sp,
    )
}

@Composable
fun BottomGestureGuard(modifier: Modifier = Modifier) {
    Box(
        modifier
            .fillMaxWidth()
            .windowInsetsBottomHeight(WindowInsets.mandatorySystemGestures)
            .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } },
    )
}

fun Modifier.overlayTouchBlock(): Modifier = composed {
    clickable(
        indication = null,
        interactionSource = remember { MutableInteractionSource() },
        onClick = {},
    )
}

/** Fires stream extraction & media socket warm-up on tap/hold, ignoring scroll swipes. */
fun Modifier.prefetchOnPress(videoId: String): Modifier = pointerInput(videoId) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val change = event.changes.firstOrNull { it.id == down.id } ?: break
            if ((change.position - down.position).getDistance() > 18f) {
                break
            }
            if (!change.pressed || change.uptimeMillis - down.uptimeMillis >= 70L) {
                runCatching {
                    StreamCache.prefetch(videoId, fromUserTap = true)
                    Net.prewarmMediaConnection()
                }
                break
            }
        }
    }
}

val LocalVideoMenu = staticCompositionLocalOf<(VideoItem) -> Unit> { {} }

@Composable
fun Thumbnail(
    url: String?,
    modifier: Modifier = Modifier,
    radius: Int = 22,
    videoId: String? = null,
    decodeWidth: Int = 640,
    decodeHeight: Int = 360,
) {
    val context = LocalContext.current
    val id = remember(url, videoId) { videoId ?: url?.let(::ytVideoIdFromThumbUrl) }
    var fallbackStep by remember(url, id) { mutableIntStateOf(0) }
    val resolvedUrl = remember(url, id, fallbackStep) {
        when {
            id == null -> url
            fallbackStep == 0 -> sharpenFeedThumbnail(url, id)
            fallbackStep == 1 -> "https://i.ytimg.com/vi/$id/hqdefault.jpg"
            fallbackStep == 2 -> "https://i.ytimg.com/vi/$id/mqdefault.jpg"
            else -> url
        }
    }
    val allowHwBitmaps = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val request = remember(resolvedUrl, context, allowHwBitmaps, decodeWidth, decodeHeight) {
        resolvedUrl?.let {
            ImageRequest.Builder(context)
                .data(it)
                .size(decodeWidth, decodeHeight)
                .precision(Precision.INEXACT)
                .crossfade(false)
                .allowHardware(allowHwBitmaps)
                .memoryCachePolicy(CachePolicy.ENABLED)
                .diskCachePolicy(CachePolicy.ENABLED)
                .build()
        }
    }
    val clippedModifier = if (radius > 0) {
        modifier
            .clip(RoundedCornerShape(radius.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
    } else {
        modifier.background(MaterialTheme.colorScheme.surfaceContainerHighest)
    }
    AsyncImage(
        model = request,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        onSuccess = { state ->
            if (id != null && fallbackStep < 3 && state.result.drawable.intrinsicWidth in 1..130) {
                fallbackStep++
            }
        },
        onError = {
            if (id != null && fallbackStep < 3) {
                fallbackStep++
            }
        },
        modifier = clippedModifier,
    )
}

@Composable
fun DurationPill(seconds: Long, modifier: Modifier = Modifier, small: Boolean = false, isLive: Boolean = false) {
    if (isLive) {
        val fontSize = if (small) 10.sp else 11.sp
        Row(
            modifier = modifier
                .clip(RoundedCornerShape(4.dp))
                .background(Color(0xFFCC0000))
                .padding(horizontal = if (small) 5.dp else 6.dp, vertical = if (small) 1.5.dp else 2.5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Box(Modifier.size(5.dp).clip(CircleShape).background(Color.White))
            Text(
                "LIVE",
                color = Color.White,
                fontSize = fontSize,
                lineHeight = fontSize,
                fontWeight = FontWeight.Bold,
            )
        }
        return
    }
    if (seconds <= 0) return
    val fontSize = if (small) 10.5.sp else 11.5.sp
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(Color.Black.copy(alpha = 0.76f))
            .padding(horizontal = if (small) 5.dp else 6.dp, vertical = if (small) 1.dp else 2.dp),
    ) {
        Text(
            formatDuration(seconds * 1000),
            color = Color.White,
            fontSize = fontSize,
            lineHeight = fontSize,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
fun ChannelAvatar(
    url: String?,
    name: String,
    size: Int = 40,
    selected: Boolean = false,
    ringSlot: Boolean = false,
) {
    val c = MaterialTheme.colorScheme
    val context = LocalContext.current
    val density = LocalDensity.current
    val minPx = remember(size, density) {
        (size.dp.value * density.density * 2f).roundToInt().coerceIn(88, 240)
    }
    val model = remember(url, minPx) { url?.let { sharpenChannelAvatarUrl(normalizeChannelAvatarUrl(it), minPx) } }
    val allowHwBitmaps = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val request = remember(model, context, allowHwBitmaps) {
        model?.let {
            ImageRequest.Builder(context)
                .data(it)
                .size(160, 160)
                .precision(Precision.INEXACT)
                .crossfade(false)
                .allowHardware(allowHwBitmaps)
                .memoryCachePolicy(CachePolicy.ENABLED)
                .diskCachePolicy(CachePolicy.ENABLED)
                .build()
        }
    }
    var imageLoaded by remember(model) { mutableStateOf(false) }
    val outer = if (ringSlot) (size + 4).dp else size.dp
    Box(modifier = Modifier.size(outer), contentAlignment = Alignment.Center) {
        if (selected) {
            Box(Modifier.fillMaxSize().border(2.dp, Color.White, CircleShape))
        }
        Box(
            modifier = Modifier
                .size(size.dp)
                .clip(if (url != null) CircleShape else CookieShape)
                .background(c.tertiaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            if (!imageLoaded) {
                Text(
                    name.trim().trimStart('@').take(1).uppercase(),
                    color = c.onTertiaryContainer,
                    fontWeight = FontWeight.Black,
                    fontSize = (size * 0.4f).sp,
                )
            }
            if (request != null) {
                AsyncImage(
                    model = request,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    onSuccess = { imageLoaded = true },
                    modifier = Modifier.size(size.dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun VideoCard(video: VideoItem, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = MaterialTheme.colorScheme
    val menu = LocalVideoMenu.current
    val view = LocalView.current
    val tv = TvMode.isTv
    val meta = remember(video.channel, video.views, video.uploaded, video.isLive) {
        metaLine(video.channel, video.views, video.uploaded, video.isLive)
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .smoothItemEntrance(key = video.id, liftDp = 14f, durationMs = 220)
            .then(if (tv) Modifier.tvFocusRing() else Modifier)
            .prefetchOnPress(video.id)
            .combinedClickable(
                interactionSource = null,
                indication = null,
                onLongClick = {
                    runCatching { view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS) }
                    menu(video)
                },
                onClick = {
                    runCatching { view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP) }
                    onClick()
                },
            )
            .padding(bottom = 18.dp),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
                .clip(RoundedCornerShape(16.dp)),
        ) {
            Thumbnail(
                video.thumbnail,
                Modifier.fillMaxWidth().aspectRatio(16f / 9f),
                radius = 0,
                videoId = video.id,
            )
            DurationPill(video.durationSec, Modifier.align(Alignment.BottomEnd).padding(8.dp), isLive = video.isLive)
            ResumeBar(video.id, Modifier.align(Alignment.BottomStart))
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 6.dp, top = 11.dp),
            verticalAlignment = Alignment.Top,
        ) {
            val openChannel = LocalChannelOpener.current
            Box(
                modifier = if (video.channelUrl != null) {
                    Modifier.clickable(interactionSource = null, indication = null) {
                        runCatching { view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP) }
                        video.channelUrl?.let(openChannel)
                    }
                } else {
                    Modifier
                }
            ) {
                ChannelAvatar(video.feedAvatar(), video.channel, size = 36)
            }
            Spacer(Modifier.width(11.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    video.title,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.5.sp,
                    lineHeight = 19.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    meta,
                    color = c.onSurfaceVariant,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clickable(interactionSource = null, indication = null) {
                        runCatching { view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP) }
                        menu(video)
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.MoreHoriz,
                    contentDescription = "Options",
                    tint = c.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun VideoRow(video: VideoItem, onClick: () -> Unit, trailing: (@Composable () -> Unit)? = null) {
    val c = MaterialTheme.colorScheme
    val menu = LocalVideoMenu.current
    val view = LocalView.current
    val tv = TvMode.isTv
    val subLine = remember(video.channel, video.views, video.isLive) {
        val viewsLabel = if (video.isLive) {
            video.views.takeIf { it >= 0 }?.let { "${formatCount(it)} watching" } ?: "Live"
        } else {
            video.views.takeIf { it >= 0 }?.let { "▷ ${formatCount(it)}" }
        }
        listOfNotNull(video.channel.ifBlank { null }, viewsLabel).joinToString(" · ")
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (tv) Modifier.tvFocusRing() else Modifier)
            .combinedClickable(
                interactionSource = null,
                indication = null,
                onLongClick = {
                    runCatching { view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS) }
                    menu(video)
                },
                onClick = {
                    runCatching { view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP) }
                    onClick()
                },
            )
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(140.dp)) {
            Thumbnail(
                url = video.thumbnail,
                modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f),
                radius = 14,
                videoId = video.id,
                decodeWidth = 320,
                decodeHeight = 180,
            )
            DurationPill(video.durationSec, Modifier.align(Alignment.BottomEnd).padding(6.dp), small = true, isLive = video.isLive)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(video.title, fontWeight = FontWeight.Bold, fontSize = 14.sp, lineHeight = 18.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(4.dp))
            Text(
                subLine,
                color = c.onSurfaceVariant,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        trailing?.invoke()
    }
}

@Composable
fun ResumeBar(videoId: String, modifier: Modifier = Modifier) {
    val progress = ResumeStore.progress(videoId) ?: return
    val c = MaterialTheme.colorScheme
    Box(modifier.fillMaxWidth().height(3.dp).background(Color.White.copy(alpha = 0.45f))) {
        Box(Modifier.fillMaxWidth(progress).fillMaxHeight().background(c.primary))
    }
}

@Composable
fun EmptyState(
    icon: ImageVector,
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null,
) {
    val c = MaterialTheme.colorScheme
    Column(
        modifier = modifier.fillMaxWidth().padding(horizontal = 36.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier.size(72.dp).clip(SunnyShape).background(c.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = c.onPrimaryContainer, modifier = Modifier.size(32.dp))
        }
        Spacer(Modifier.height(18.dp))
        Text(title, fontFamily = RoundedHeavy, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Text(body, color = c.onSurfaceVariant, fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center)
        if (action != null) {
            Spacer(Modifier.height(20.dp))
            action()
        }
    }
}

@Composable
fun PillButton(text: String, onClick: () -> Unit, icon: ImageVector? = null) {
    val c = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .pressable(onClick = onClick)
            .height(44.dp)
            .clip(CircleShape)
            .background(c.primary)
            .padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, null, tint = c.onPrimary, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
        }
        Text(text, color = c.onPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
    }
}

fun formatDuration(ms: Long): String {
    val total = (ms / 1000).coerceAtLeast(0)
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

fun formatCount(n: Long): String {
    val lang = LanguageSettings.effectiveLanguageCode()
    if (lang == "hi") {
        return when {
            n < 1_000 -> n.toString()
            n < 100_000 -> trimmed(n / 1_000.0) + " हज़ार"
            n < 10_000_000 -> trimmed(n / 100_000.0) + " लाख"
            else -> trimmed(n / 10_000_000.0) + " करोड़"
        }
    }
    return when {
        n < 1_000 -> n.toString()
        n < 1_000_000 -> trimmed(n / 1_000.0) + "K"
        n < 1_000_000_000 -> trimmed(n / 1_000_000.0) + "M"
        else -> trimmed(n / 1_000_000_000.0) + "B"
    }
}

fun formatStatCount(n: Long): String = when {
    n < 1_000 -> n.toString()
    n < 1_000_000 -> statCompact(n / 1_000.0, "K")
    n < 1_000_000_000 -> statCompact(n / 1_000_000.0, "M")
    else -> statCompact(n / 1_000_000_000.0, "B")
}

@Composable
fun ChannelNameWithBadge(
    name: String,
    verified: Boolean,
    modifier: Modifier = Modifier,
    fontSize: TextUnit = 20.sp,
    maxLines: Int = 2,
    letterSpacing: TextUnit = TextUnit.Unspecified,
) {
    val c = MaterialTheme.colorScheme
    val badge = if (fontSize >= 22.sp) 18.dp else 16.dp
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Text(
            name,
            modifier = Modifier.weight(1f, fill = false),
            fontFamily = RoundedHeavy,
            fontWeight = FontWeight.ExtraBold,
            fontSize = fontSize,
            letterSpacing = letterSpacing,
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis,
        )
        if (verified) {
            Spacer(Modifier.width(5.dp))
            Icon(Icons.Rounded.Verified, "Verified", Modifier.size(badge), tint = c.onSurfaceVariant)
        }
    }
}

fun channelStatLine(subscribers: Long, videoCount: Long): String = listOfNotNull(
    subscribers.takeIf { it > 0 }?.let { "${formatStatCount(it)} ${I18n.t("subscribers", "subscribers")}" },
    videoCount.takeIf { it > 0 }?.let { "${formatStatCount(it)} ${I18n.t("videos", "videos")}" },
).joinToString(" · ")

private fun trimmed(v: Double): String =
    if (v >= 100 || v == Math.floor(v)) v.toLong().toString() else "%.1f".format(v).removeSuffix(".0")

private fun statCompact(v: Double, suffix: String): String {
    val text = when {
        v >= 100 -> "%.0f".format(v)
        v >= 10 -> "%.1f".format(v)
        else -> "%.2f".format(v)
    }.trimEnd('0').trimEnd('.')
    return text + suffix
}

fun metaLine(channel: String, views: Long, uploaded: String?, isLive: Boolean = false): String =
    if (isLive) {
        listOfNotNull(
            channel.ifBlank { null },
            views.takeIf { it >= 0 }?.let { "${formatCount(it)} ${I18n.t("watching", "watching")}" } ?: I18n.t("live_now", "Live now"),
        ).joinToString(" · ")
    } else {
        listOfNotNull(
            channel.ifBlank { null },
            views.takeIf { it >= 0 }?.let { "▷ ${formatCount(it)}" },
            uploaded?.ifBlank { null }?.let { I18n.translateTimeAgo(it) },
        ).joinToString(" · ")
    }

@Composable
fun CommunityCard(post: CommunityPost, modifier: Modifier = Modifier) {
    val c = MaterialTheme.colorScheme
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ChannelAvatar(post.avatar, post.author, size = 36)
            Spacer(Modifier.width(10.dp))
            Column {
                Text(post.author, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                post.published?.let {
                    Text(it, color = c.onSurfaceVariant, fontSize = 12.sp)
                }
            }
        }
        if (post.text.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            Text(post.text, fontSize = 14.sp, lineHeight = 20.sp)
        }
        if (!post.image.isNullOrBlank()) {
            Spacer(Modifier.height(10.dp))
            Thumbnail(post.image, Modifier.fillMaxWidth().aspectRatio(16f / 9f), radius = 12)
        }
        if (post.likes != null) {
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.ThumbUp, contentDescription = "Likes", tint = c.onSurfaceVariant, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(post.likes, color = c.onSurfaceVariant, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            }
        }
        Spacer(Modifier.height(12.dp))
        Box(Modifier.fillMaxWidth().height(1.dp).background(c.outlineVariant.copy(alpha = 0.3f)))
    }
}
