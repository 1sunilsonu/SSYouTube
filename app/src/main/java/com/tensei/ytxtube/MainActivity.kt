package com.tensei.ytxtube

import android.Manifest
import android.app.Activity
import android.content.ComponentCallbacks2
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.view.HapticFeedbackConstants
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.tappableElement
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import androidx.core.content.ContextCompat
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

object LiquidMiniPlayerPref {
    private const val PREFS_NAME = "mini_player_settings"
    private const val KEY_ENABLED = "liquid_mini_player"
    private var initialized = false
    var enabled by mutableStateOf(false)
        private set

    fun init(context: Context) {
        if (initialized) return
        initialized = true
        runCatching {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val fallback = runCatching { MiniPlayerSettings.useLiquidMiniPlayer }.getOrDefault(false)
            val value = if (prefs.contains(KEY_ENABLED)) prefs.getBoolean(KEY_ENABLED, fallback) else fallback
            enabled = value
            syncLegacy(context, value)
        }
    }

    fun set(context: Context, value: Boolean) {
        initialized = true
        enabled = value
        runCatching {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_ENABLED, value)
                .apply()
        }
        syncLegacy(context, value)
    }

    private fun syncLegacy(context: Context, value: Boolean) {
        runCatching {
            val clazz = MiniPlayerSettings::class.java
            clazz.methods.firstOrNull {
                (it.name == "updateUseLiquidMiniPlayer" || it.name == "setUseLiquidMiniPlayer") && it.parameterCount == 1
            }?.invoke(MiniPlayerSettings, value)
            clazz.declaredFields.forEach { field ->
                field.isAccessible = true
                val held = field.get(MiniPlayerSettings)
                if (held is MutableState<*>) {
                    @Suppress("UNCHECKED_CAST")
                    (held as MutableState<Boolean>).value = value
                } else if (field.type == Boolean::class.javaPrimitiveType || field.type == Boolean::class.java) {
                    field.setBoolean(MiniPlayerSettings, value)
                }
            }
            clazz.methods.firstOrNull { it.name == "init" && it.parameterCount == 1 }
                ?.invoke(MiniPlayerSettings, context)
        }
    }
}

object PipPref {
    private const val PREFS_NAME = "pip_settings"
    private const val KEY_ENABLED = "enabled"
    private var initialized = false
    var enabled by mutableStateOf(true)
        private set

    fun init(context: Context) {
        if (initialized) return
        initialized = true
        runCatching {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val fallback = runCatching { PipSettings.enabled }.getOrDefault(true)
            val value = if (prefs.contains(KEY_ENABLED)) prefs.getBoolean(KEY_ENABLED, fallback) else fallback
            enabled = value
            syncLegacy(context, value)
        }
    }

    fun set(context: Context, value: Boolean) {
        initialized = true
        enabled = value
        runCatching {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_ENABLED, value)
                .apply()
        }
        syncLegacy(context, value)
    }

    private fun syncLegacy(context: Context, value: Boolean) {
        runCatching {
            val clazz = PipSettings::class.java
            clazz.methods.firstOrNull {
                (it.name == "updateEnabled" || it.name == "setEnabled") && it.parameterCount == 1
            }?.invoke(PipSettings, value)
            clazz.declaredFields.forEach { field ->
                field.isAccessible = true
                val held = field.get(PipSettings)
                if (held is MutableState<*>) {
                    @Suppress("UNCHECKED_CAST")
                    (held as MutableState<Boolean>).value = value
                } else if (field.type == Boolean::class.javaPrimitiveType || field.type == Boolean::class.java) {
                    field.setBoolean(PipSettings, value)
                }
            }
            clazz.methods.firstOrNull { it.name == "init" && it.parameterCount == 1 }
                ?.invoke(PipSettings, context)
        }
    }
}

private object ColdStartSplashState {
    var hasPlayed = false
}

private fun enforceSmoothRefreshRate(activity: Activity) {
    runCatching {
        val target = RefreshRateSettings.targetHz
        val win = activity.window ?: return@runCatching
        val lp: WindowManager.LayoutParams = win.attributes
        val disp = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            activity.display
        } else {
            @Suppress("DEPRECATION")
            activity.windowManager?.defaultDisplay
        }
        if (disp != null) {
            val modes = disp.supportedModes
            val desiredHz = if (target > 0) target.toFloat() else modes.maxOfOrNull { it.refreshRate } ?: 90f
            val bestMode = modes
                .filter { it.physicalWidth == disp.mode.physicalWidth && it.physicalHeight == disp.mode.physicalHeight }
                .minByOrNull { abs(it.refreshRate - desiredHz) }
                ?: modes.minByOrNull { abs(it.refreshRate - desiredHz) }
            if (bestMode != null) {
                lp.preferredDisplayModeId = bestMode.modeId
                lp.preferredRefreshRate = bestMode.refreshRate
                win.attributes = lp
            }
        } else if (target > 0) {
            lp.preferredRefreshRate = target.toFloat()
            win.attributes = lp
        }
    }
}

class MainActivity : ComponentActivity() {
    private val notificationPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}
    internal var playerHolder: PlayerState? = null
    internal var shortsPlayerHolder: androidx.media3.exoplayer.ExoPlayer? = null
    internal var pipController: PipController? = null
    internal var intentHandler: ((Intent) -> Unit)? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        GlassSettings.init(this)
        GlassQuality.init(this)
        LiquidMiniPlayerPref.init(this)
        PipPref.init(this)
        SessionWarmup.init(this)
        enableEdgeToEdge()
        RefreshRateSettings.applyToActivity(this)
        enforceSmoothRefreshRate(this)
        enableHdrOutput()

        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            runCatching { notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS) }
        }
        val shouldPlayWelcome = savedInstanceState == null && !ColdStartSplashState.hasPlayed
        if (shouldPlayWelcome) {
            ColdStartSplashState.hasPlayed = true
        }
        setContent {
            YtxTubeTheme {
                Box(modifier = Modifier.fillMaxSize()) {
                    YtxTubeApp()
                    if (shouldPlayWelcome) {
                        SunilSonuLiquidGlassSplash()
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        RefreshRateSettings.applyToActivity(this)
        enforceSmoothRefreshRate(this)
    }

    override fun onPause() {
        super.onPause()
        shortsPlayerHolder?.pause()
    }

    override fun onStop() {
        super.onStop()
        shortsPlayerHolder?.pause()
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (!PipPref.enabled) return
        val sp = shortsPlayerHolder
        if (sp != null && sp.isPlaying) {
            sp.pause()
            return
        }
        val pip = pipController ?: return
        if (!pip.supported) return
        val p = playerHolder
        if (p != null && p.isPlaying && !p.isMusicMode) {
            runCatching { pip.enter(p.videoAspect.takeIf { it > 0 } ?: (16f / 9f)) }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        intentHandler?.invoke(intent)
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) {
            SessionWarmup.onMemoryPressure()
        }
    }

    override fun onLowMemory() {
        super.onLowMemory()
        SessionWarmup.onMemoryPressure()
    }

    private fun enableHdrOutput() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        runCatching {
            val disp = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                display
            } else {
                @Suppress("DEPRECATION")
                windowManager?.defaultDisplay
            } ?: return
            if (disp.hdrCapabilities?.supportedHdrTypes?.isNotEmpty() == true) {
                window.colorMode = android.content.pm.ActivityInfo.COLOR_MODE_HDR
            }
        }
    }
}

enum class Tab(val defaultLabel: String, val icon: ImageVector, val selectedIcon: ImageVector) {
    Home("Home", Icons.Outlined.Home, Icons.Rounded.Home),
    Shorts("Shorts", Icons.Outlined.PlayCircle, Icons.Rounded.PlayCircle),
    Library("Library", Icons.Outlined.VideoLibrary, Icons.Rounded.VideoLibrary),
    Downloads("Saved", Icons.Outlined.Download, Icons.Rounded.Download);

    val label: String
        get() = when (this) {
            Home -> I18n.t("tab_home", defaultLabel)
            Shorts -> I18n.t("tab_shorts", defaultLabel)
            Library -> I18n.t("tab_library", defaultLabel)
            Downloads -> I18n.t("tab_downloads", defaultLabel)
        }
}

private val NavHeight = 64.dp
private val NavWidth = 368.dp
private val NavLift = 10.dp
private val MiniWidth = 368.dp
private val MiniGap = 8.dp

@Composable
fun YtxTubeApp() {
    val c = MaterialTheme.colorScheme
    val appContext = LocalContext.current
    val activity = remember(appContext) { appContext.findActivity() } ?: return
    val mainActivity = activity as? MainActivity

    val player = rememberPlayerState()
    val scope = rememberCoroutineScope()
    val search = remember { SearchState(scope) }
    val lib = remember { LibraryData(scope) }
    var signingIn by remember { mutableStateOf(false) }
    var openSettings by remember { mutableStateOf(false) }
    var openPlaylist by remember { mutableStateOf<PlaylistRef?>(null) }
    var openChannel by remember { mutableStateOf<String?>(null) }
    var shortsEntry by remember { mutableStateOf<VideoItem?>(null) }
    var openAllSubscriptions by remember { mutableStateOf(false) }
    var openSearch by remember { mutableStateOf(false) }
    var tab by rememberSaveable { mutableStateOf(Tab.Home) }
    var isShortsCommentsOpen by remember { mutableStateOf(false) }

    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current

    LaunchedEffect(tab) { if (tab == Tab.Shorts && player.isPlaying) player.togglePlay() }
    LaunchedEffect(openSearch) {
        if (openSearch) {
            search.reset()
        } else {
            runCatching { focusManager.clearFocus(force = true) }
            runCatching { keyboard?.hide() }
        }
    }

    var channelState by remember { mutableStateOf<ChannelState?>(null) }
    val playlistFeed = remember(openPlaylist?.id) { openPlaylist?.let { lib.playlistFeed(it.id) } }
    val updateState = remember { UpdateState(scope) }
    val appFlipRotation = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        LiquidMiniPlayerPref.init(appContext)
        PipPref.init(appContext)
        delay(600)
        SessionWarmup.start(appContext)
        delay(800)
        updateState.check()
    }
    LaunchedEffect(updateState.message) {
        updateState.message?.let { message ->
            android.widget.Toast.makeText(appContext, message, android.widget.Toast.LENGTH_SHORT).show()
            updateState.message = null
        }
    }

    val scrollToTop = remember { mutableStateMapOf<Tab, Int>() }
    val reduced = rememberReducedMotion()
    val morph = remember { PlayerMorph(scope) { expanded -> player.expanded = expanded } }
    var miniOffsetX by remember { mutableFloatStateOf(0f) }
    var miniOffsetY by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(player.current?.id) {
        miniOffsetX = 0f
        miniOffsetY = 0f
    }

    val glassEnabled = GlassQuality.effectsSupported
    val pageBackdrop = rememberLayerBackdrop()
    val playerBackdrop = rememberLayerBackdrop()

    // Keep screen awake only when actively watching video (let screen turn off for audio playback)
    val rootView = LocalView.current
    val keepScreenAwake = player.isPlaying && !player.isMusicMode && !AudioOnly.enabled
    DisposableEffect(keepScreenAwake) {
        rootView.keepScreenOn = keepScreenAwake
        onDispose { rootView.keepScreenOn = false }
    }

    LaunchedEffect(player.expanded) {
        if (player.expanded) {
            runCatching { focusManager.clearFocus(force = true) }
            runCatching { keyboard?.hide() }
        }
    }

    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            when (event) {
                androidx.lifecycle.Lifecycle.Event.ON_STOP -> player.setBackground(true)
                androidx.lifecycle.Lifecycle.Event.ON_START -> player.setBackground(false)
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }

    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    val stackBottom = navBottom.coerceAtLeast(8.dp) +
        if (WindowInsets.tappableElement.asPaddingValues().calculateBottomPadding() > 0.dp) 10.dp else 0.dp

    val navTop = stackBottom + NavLift + NavHeight
    var optionsFor by remember { mutableStateOf<VideoItem?>(null) }
    var downloadNotice by remember { mutableStateOf<String?>(null) }
    var downloadingVideo by remember { mutableStateOf<VideoItem?>(null) }
    var downloadBannerDismissed by remember { mutableStateOf(false) }

    LaunchedEffect(Downloads.busy) {
        if (Downloads.busy) {
            downloadBannerDismissed = false
        }
    }
    LaunchedEffect(downloadNotice) {
        if (downloadNotice != null && !Downloads.busy) {
            delay(3500)
            downloadNotice = null
        }
    }
    val hasMini = player.current != null

    val contentPadding = PaddingValues(
        bottom = navTop + (if (hasMini) MiniHeight + MiniGap else 0.dp) + 16.dp,
    )

    val orientation = rememberOrientationController(activity)
    val playerOpen = player.current != null && player.expanded

    LaunchedEffect(RefreshRateSettings.targetHz) {
        RefreshRateSettings.applyToActivity(activity)
        enforceSmoothRefreshRate(activity)
    }

    orientation.Bind(playerOpen && !AudioOnly.enabled && !player.isMusicMode)
    val pip = remember(activity) { PipController(activity as ComponentActivity) }

    SideEffect {
        mainActivity?.playerHolder = player
        mainActivity?.pipController = pip
    }

    val isVideoPlaying = player.isPlaying && !player.isMusicMode
    val isShortsPlaying = (tab == Tab.Shorts || shortsEntry != null) && mainActivity?.shortsPlayerHolder?.isPlaying == true

    LaunchedEffect(isVideoPlaying, isShortsPlaying, player.videoAspect, PipPref.enabled) {
        if (!PipPref.enabled) {
            pip.updateAutoPip(false)
        } else if (isShortsPlaying) {
            pip.updateAutoPip(true, 9f / 16f)
        } else if (isVideoPlaying) {
            pip.updateAutoPip(true, player.videoAspect.takeIf { it > 0 } ?: (16f / 9f))
        } else {
            pip.updateAutoPip(false)
        }
    }

    fun handleIntent(inIntent: Intent?) {
        val target = parseIncomingIntent(inIntent) ?: return
        if (target.isShort) {
            shortsEntry = VideoItem(
                id = target.videoId,
                title = "",
                channel = "",
                channelUrl = null,
                thumbnail = "https://i.ytimg.com/vi/${target.videoId}/hqdefault.jpg",
                avatar = null,
                durationSec = 0L,
                views = 0L,
                uploaded = null,
            )
        } else {
            player.open(
                VideoItem(
                    id = target.videoId,
                    title = "",
                    channel = "",
                    channelUrl = null,
                    thumbnail = "https://i.ytimg.com/vi/${target.videoId}/hqdefault.jpg",
                    avatar = null,
                    durationSec = 0L,
                    views = 0L,
                    uploaded = null,
                )
            )
            player.expanded = true
        }
    }

    DisposableEffect(mainActivity) {
        mainActivity?.intentHandler = { handleIntent(it) }
        handleIntent(mainActivity?.intent)
        onDispose { mainActivity?.intentHandler = null }
    }

    pip.Bind(onClosed = { player.controller?.pause() })
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val isTabletOrTv = TvMode.isTv || LocalConfiguration.current.smallestScreenWidthDp >= 600

    val fullscreenBeforePip = remember { mutableStateOf(false) }
    val showFullscreen = if (pip.active) fullscreenBeforePip.value
        else if (isTabletOrTv) (playerOpen && (player.fullscreen || player.portraitFullscreen) && !player.isMusicMode)
        else (playerOpen && (landscape || player.fullscreen || player.portraitFullscreen) && !player.isMusicMode)
    SideEffect { if (!pip.active) fullscreenBeforePip.value = showFullscreen }
    LaunchedEffect(showFullscreen) { player.fullscreen = showFullscreen }
    SystemBarsHidden(showFullscreen)

    fun exitFullscreen() {
        player.portraitFullscreen = false
        player.fullscreen = false
        player.expanded = true
        orientation.exitFullscreen()
    }

    fun toggleFullscreen() {
        when {
            showFullscreen -> exitFullscreen()
            player.portraitVideo -> player.portraitFullscreen = true
            isTabletOrTv -> player.fullscreen = true
            else -> orientation.enterFullscreen()
        }
    }

    BackHandler(enabled = showFullscreen) { exitFullscreen() }
    BackHandler(enabled = !showFullscreen && player.expanded) { player.expanded = false }
    BackHandler(enabled = !player.expanded && openSettings) { openSettings = false }
    BackHandler(enabled = !player.expanded && openAllSubscriptions && openChannel == null) { openAllSubscriptions = false }
    BackHandler(enabled = !player.expanded && tab != Tab.Home && openPlaylist == null && openChannel == null && !openAllSubscriptions) {
        if (tab == Tab.Shorts && isShortsPlaying && PipPref.enabled && pip.supported) {
            val entered = runCatching { pip.enter(9f / 16f) }.getOrDefault(false)
            if (!entered) tab = Tab.Home
        } else {
            tab = Tab.Home
        }
    }
    BackHandler(enabled = !player.expanded && openSearch) { openSearch = false }
    BackHandler(enabled = !player.expanded && openPlaylist != null) { openPlaylist = null }
    BackHandler(enabled = signingIn) { signingIn = false }
    BackHandler(enabled = !player.expanded && openChannel != null) { openChannel = null }

    BackHandler(enabled = shortsEntry != null) {
        mainActivity?.shortsPlayerHolder?.pause()
        shortsEntry = null
    }
    BackHandler(enabled = updateState.visible) { updateState.dismiss() }

    val canHandleRootBack = !player.expanded && !openSettings && !openAllSubscriptions &&
        tab == Tab.Home && openPlaylist == null && openChannel == null &&
        !openSearch && !signingIn && !showFullscreen && shortsEntry == null && !updateState.visible
    BackHandler(enabled = canHandleRootBack) {
        if (isVideoPlaying && PipPref.enabled && pip.supported) {
            val entered = runCatching { pip.enter(player.videoAspect.takeIf { it > 0 } ?: (16f / 9f)) }.getOrDefault(false)
            if (!entered) {
                pip.updateAutoPip(false)
                activity.moveTaskToBack(true)
            }
        } else {
            mainActivity?.shortsPlayerHolder?.pause()
            pip.updateAutoPip(false)
            activity.moveTaskToBack(true)
        }
    }

    val density = LocalDensity.current

    // Scroll-aware compact Liquid Glass navigation bar + synchronized mini player scaling
    var navBarCompact by remember { mutableStateOf(false) }
    val navScrollDownThresholdPx = with(density) { 16.dp.toPx() }
    val navScrollUpThresholdPx = with(density) { 10.dp.toPx() }
    val navScrollConnection = remember(navScrollDownThresholdPx, navScrollUpThresholdPx) {
        object : NestedScrollConnection {
            private var accY = 0f

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                val dy = if (consumed.y != 0f) consumed.y else if (available.y > 0f) available.y else 0f
                if (abs(dy) < 0.5f) return Offset.Zero
                if ((dy < 0f && accY > 0f) || (dy > 0f && accY < 0f)) {
                    accY = 0f
                }
                accY += dy
                if (accY <= -navScrollDownThresholdPx) {
                    if (!navBarCompact) navBarCompact = true
                    accY = 0f
                } else if (accY >= navScrollUpThresholdPx) {
                    if (navBarCompact) navBarCompact = false
                    accY = 0f
                }
                return Offset.Zero
            }
        }
    }
    LaunchedEffect(tab, openSearch, openChannel, openPlaylist, openAllSubscriptions, scrollToTop[tab], player.expanded) {
        navBarCompact = false
    }
    val isNavCompact = navBarCompact && tab != Tab.Shorts
    val miniCompactShiftState = animateFloatAsState(
        targetValue = if (isNavCompact) 1f else 0f,
        animationSpec = if (reduced) snap() else spring(
            dampingRatio = 0.80f,
            stiffness = 380f,
        ),
        label = "miniNavCompactShift",
    )

    LaunchedEffect(player.expanded, player.current?.id) {
        if (player.current == null) morph.progress.snapTo(0f) else morph.animateTo(player.expanded, reduced)
    }
    val showPlayer by remember {
        derivedStateOf { player.current != null && (player.expanded || morph.dragging || morph.progress.isRunning || morph.progress.value > 0f) }
    }
    BoxWithConstraints(Modifier.fillMaxSize().background(c.surface)) {
        val stageAspect = player.stageAspect
        val stageTopPx = with(density) {
            WindowInsets.statusBars.asPaddingValues().calculateTopPadding().toPx()
        }
        val isLiquidMini = player.isMusicMode || LiquidMiniPlayerPref.enabled
        val geometry = remember(constraints.maxWidth, constraints.maxHeight, stackBottom, density, stageAspect, stageTopPx, miniOffsetX, miniOffsetY, isLiquidMini) {
            with(density) {
                val w = constraints.maxWidth.toFloat()
                val h = constraints.maxHeight.toFloat()
                val miniBottom = h - (navTop + MiniGap).toPx()
                val side = StageSideGap.toPx()
                val stageTop = stageTopPx
                val stage = Rect(side, stageTop, w - side, stageTop + (w - 2 * side) / stageAspect)

                if (isLiquidMini) {
                    val miniW = minOf(w - 32.dp.toPx(), MiniWidth.toPx())
                    val miniLeft = (w - miniW) / 2f
                    val miniCard = Rect(miniLeft, miniBottom - MiniHeight.toPx(), miniLeft + miniW, miniBottom)
                    val thumb = Rect(
                        Offset(miniCard.left + MiniThumbStart.toPx(), miniCard.top + (MiniHeight - MiniThumbHeight).toPx() / 2f),
                        Size(MiniThumbWidth.toPx(), MiniThumbHeight.toPx()),
                    )
                    MorphGeometry(
                        screen = Size(w, h),
                        miniCard = miniCard,
                        miniThumb = thumb,
                        stage = stage,
                        miniRadius = MiniRadius.toPx(),
                        thumbRadius = MiniThumbRadius.toPx(),
                        stageRadius = StageRadius.toPx(),
                    )
                } else {
                    val cardWidth = 200.dp.toPx().coerceAtMost(w - 32.dp.toPx())
                    val cardHeight = cardWidth * 9f / 16f
                    val cardRight = w - 16.dp.toPx()
                    val baseCard = Rect(cardRight - cardWidth, miniBottom - cardHeight, cardRight, miniBottom)
                    val miniCard = baseCard.translate(miniOffsetX, miniOffsetY)
                    MorphGeometry(
                        screen = Size(w, h),
                        miniCard = miniCard,
                        miniThumb = miniCard,
                        stage = stage,
                        miniRadius = 12.dp.toPx(),
                        thumbRadius = 12.dp.toPx(),
                        stageRadius = StageRadius.toPx(),
                    )
                }
            }
        }
        SideEffect { morph.geometry = geometry }

        val sharedSurface = remember(player) {
            androidx.compose.runtime.movableContentOf { m: Modifier -> VideoSurface(player.controller, m) }
        }
        CompositionLocalProvider(
            LocalVideoSurface provides if (pip.active) NoVideoSurface else sharedSurface,
            LocalPictureInPicture provides pip,
            LocalGlassBackdrop provides if (glassEnabled) pageBackdrop else null,
            LocalVideoMenu provides { optionsFor = it },
            LocalChannelOpener provides { url ->
                player.expanded = false
                if (channelState?.url != url) channelState = ChannelState(url, scope)
                openChannel = url
            },
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .nestedScroll(navScrollConnection)
                    .then(if (glassEnabled) Modifier.layerBackdrop(pageBackdrop) else Modifier)
                    .background(c.surface)
                    .then(
                        if (appFlipRotation.value != 0f) {
                            Modifier.graphicsLayer {
                                rotationY = appFlipRotation.value
                                cameraDistance = 16f
                            }
                        } else {
                            Modifier
                        },
                    ),
            ) {
                AnimatedContent(
                    targetState = tab,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .widthIn(max = if (TvMode.isTv) 1280.dp else Dp.Unspecified)
                        .fillMaxHeight(),
                    transitionSpec = {
                        if (reduced) fadeIn(snap()) togetherWith fadeOut(snap())
                        else (fadeIn(tween(170, easing = FastOutSlowInEasing)) +
                            slideInVertically(tween(190, easing = FastOutSlowInEasing)) { (it / 45).coerceIn(6, 16) }) togetherWith
                            fadeOut(tween(120))
                    },
                    label = "tabs",
                ) { t ->
                    when (t) {
                        Tab.Home -> HomeScreen(
                            lib, contentPadding, onOpen = player::open, onSearch = { openSearch = true },
                            onSignIn = { signingIn = true }, onAccount = { openSettings = true },
                            scrollToTop = scrollToTop[Tab.Home] ?: 0,
                        )
                        Tab.Shorts -> ShortsScreen(
                            onBack = { tab = Tab.Home },
                            onSignIn = { signingIn = true },
                            onSearch = { openSearch = true },
                            bottomInset = navTop + 12.dp,
                            active = openChannel == null && !openSearch && !openSettings,
                            onOpenChannel = { url ->
                                player.expanded = false
                                if (channelState?.url != url) channelState = ChannelState(url, scope)
                                openChannel = url
                            },
                            onCommentsOpenChange = { isShortsCommentsOpen = it },
                        )
                        Tab.Library -> LibraryScreen(
                            lib, contentPadding, onOpen = player::open, onOpenPlaylist = { ref -> if (ref.id == "DL") tab = Tab.Downloads else openPlaylist = ref },
                            onOpenChannel = { url ->
                                player.expanded = false
                                if (channelState?.url != url) channelState = ChannelState(url, scope)
                                openChannel = url
                            },
                            onOpenAllSubscriptions = { openAllSubscriptions = true },
                            onSearch = { openSearch = true },
                            onSignIn = { signingIn = true }, onAccount = { openSettings = true },
                            scrollToTop = scrollToTop[Tab.Library] ?: 0,
                        )
                        Tab.Downloads -> DownloadsScreen(
                            contentPadding,
                            onOpen = player::open,
                            onOpenMusic = player::openMusic,
                            onBrowse = { tab = Tab.Home },
                            onBrowseMusic = { tab = Tab.Home },
                            onSearch = { openSearch = true },
                            onAccount = { openSettings = true },
                            scrollToTop = scrollToTop[Tab.Downloads] ?: 0,
                        )
                    }
                }

                AnimatedVisibility(
                    visible = openSearch,
                    enter = if (reduced) fadeIn(snap()) else slideInHorizontally(tween(220, easing = FastOutSlowInEasing)) { it } + fadeIn(tween(110)),
                    exit = if (reduced) fadeOut(snap()) else slideOutHorizontally(tween(200, easing = FastOutSlowInEasing)) { it } + fadeOut(tween(150)),
                ) {
                    SearchScreen(
                        search,
                        contentPadding,
                        onBack = { openSearch = false },
                        onOpen = player::open,
                    )
                }

                AnimatedVisibility(
                    visible = openPlaylist != null,
                    enter = if (reduced) fadeIn(snap()) else slideInHorizontally(tween(220, easing = FastOutSlowInEasing)) { it } + fadeIn(tween(110)),
                    exit = if (reduced) fadeOut(snap()) else slideOutHorizontally(tween(200, easing = FastOutSlowInEasing)) { it } + fadeOut(tween(150)),
                ) {
                    val pl = openPlaylist
                    val feed = playlistFeed
                    if (pl != null && feed != null) {
                        PlaylistScreen(
                            pl, feed, contentPadding,
                            onBack = { openPlaylist = null },
                            onOpen = { video ->
                                if (pl.id == "MDL") player.openMusic(video)
                                else player.open(video)
                            },
                            channelAvatarSeed = lib.channels.associate { it.id to it.avatar },
                        )
                    }
                }

                AnimatedVisibility(
                    visible = openAllSubscriptions,
                    enter = if (reduced) fadeIn(snap()) else slideInHorizontally(tween(220, easing = FastOutSlowInEasing)) { it } + fadeIn(tween(110)),
                    exit = if (reduced) fadeOut(snap()) else slideOutHorizontally(tween(200, easing = FastOutSlowInEasing)) { it } + fadeOut(tween(150)),
                ) {
                    AllSubscriptionsScreen(
                        channels = lib.channels,
                        contentPadding = contentPadding,
                        onBack = { openAllSubscriptions = false },
                    )
                }

                AnimatedVisibility(
                    visible = openChannel != null,
                    enter = if (reduced) fadeIn(snap()) else slideInHorizontally(tween(220, easing = FastOutSlowInEasing)) { it } + fadeIn(tween(110)),
                    exit = if (reduced) fadeOut(snap()) else slideOutHorizontally(tween(200, easing = FastOutSlowInEasing)) { it } + fadeOut(tween(150)),
                ) {
                    channelState?.let { ch ->
                        ChannelScreen(
                            ch,
                            contentPadding,
                            onBack = { openChannel = null },
                            onOpen = player::open,
                            onOpenShort = { video ->
                                player.expanded = false
                                shortsEntry = video
                            },
                            onMessage = { player.actionMessage = it },
                        )
                    }
                }

                AnimatedVisibility(
                    visible = openSettings,
                    enter = if (reduced) fadeIn(snap()) else slideInHorizontally(tween(220, easing = FastOutSlowInEasing)) { it } + fadeIn(tween(110)),
                    exit = if (reduced) fadeOut(snap()) else slideOutHorizontally(tween(200, easing = FastOutSlowInEasing)) { it } + fadeOut(tween(150)),
                ) {
                    SettingsScreen(
                        onBack = { openSettings = false },
                        onSignIn = { signingIn = true },
                        onSignedOut = { lib.reset(); lib.home.refresh(); player.refreshAccountState() },
                        onAccountSwitched = {
                            scope.launch {
                                appFlipRotation.animateTo(90f, tween(200, easing = androidx.compose.animation.core.FastOutLinearInEasing))
                                lib.reset()
                                lib.home.refresh()
                                player.refreshAccountState()
                                appFlipRotation.snapTo(-90f)
                                appFlipRotation.animateTo(0f, tween(240, easing = androidx.compose.animation.core.LinearOutSlowInEasing))
                            }
                        },
                        contentPadding = PaddingValues(bottom = navBottom),
                        onCheckUpdate = { updateState.check(manual = true) },
                    )
                }

                BottomGestureGuard(Modifier.align(Alignment.BottomCenter))
            }

            if (hasMini && !openSettings && tab != Tab.Shorts && shortsEntry == null) {
                val dismiss = remember { Animatable(0f) }
                LaunchedEffect(player.current?.id) { dismiss.snapTo(0f) }
                val dismissDistance = with(density) { 56.dp.toPx() }

                if (player.isMusicMode || LiquidMiniPlayerPref.enabled) {
                    LiquidMiniPlayer(
                        player,
                        onExpand = {
                            navBarCompact = false
                            player.expanded = true
                        },
                        showVideo = false,
                        backdrop = pageBackdrop,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(start = 16.dp, end = 16.dp, bottom = navTop + MiniGap)
                            .widthIn(max = MiniWidth)
                            .graphicsLayer {
                                val p = miniCompactShiftState.value
                                val s = lerp(1f, 0.78f, p)
                                scaleX = s
                                scaleY = s
                                transformOrigin = TransformOrigin(0.5f, 1f)
                                translationY = dismiss.value + p * 18.dp.toPx()
                                alpha = (if (showPlayer) 0f else 1f) * (1f - (dismiss.value / (dismissDistance * 1.6f)).coerceIn(0f, 1f))
                            }
                            .draggable(
                                state = rememberDraggableState { delta ->
                                    if (morph.progress.value <= 0f && (delta > 0f || dismiss.value > 0f)) {
                                        scope.launch { dismiss.snapTo((dismiss.value + delta).coerceAtLeast(0f)) }
                                    } else {
                                        if (navBarCompact) navBarCompact = false
                                        morph.dragBy(delta)
                                    }
                                },
                                orientation = Orientation.Vertical,
                                onDragStopped = { velocity ->
                                    if (dismiss.value > 0f) {
                                        if (dismiss.value > dismissDistance || velocity > 800f) {
                                            scope.launch {
                                                if (!reduced) dismiss.animateTo(dismissDistance * 2.2f, tween(170, easing = FastOutSlowInEasing))
                                                player.close()
                                            }
                                        } else {
                                            scope.launch { dismiss.snapTo(0f) }
                                        }
                                    } else {
                                        morph.settle(velocity, reduced)
                                    }
                                },
                            ),
                    )
                } else {
                    val cardWidthPx = with(density) { 200.dp.toPx() }
                    val screenW = constraints.maxWidth.toFloat()
                    val screenH = constraints.maxHeight.toFloat()
                    MiniPlayer(
                        state = player,
                        onExpand = {
                            navBarCompact = false
                            player.expanded = true
                        },
                        showVideo = !showPlayer && !showFullscreen,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .offset { IntOffset(miniOffsetX.roundToInt(), miniOffsetY.roundToInt()) }
                            .padding(start = 16.dp, end = 16.dp, bottom = navTop + MiniGap)
                            .widthIn(max = 200.dp)
                            .pointerInput(Unit) {
                                detectDragGestures { change, dragAmount ->
                                    change.consume()
                                    val minX = -(screenW - cardWidthPx - 32.dp.toPx()).coerceAtLeast(0f)
                                    val maxX = 0f
                                    miniOffsetX = (miniOffsetX + dragAmount.x).coerceIn(minX, maxX)
                                    val minY = -(screenH - 240.dp.toPx()).coerceAtLeast(0f)
                                    val maxY = 80.dp.toPx()
                                    miniOffsetY = (miniOffsetY + dragAmount.y).coerceIn(minY, maxY)
                                }
                            }
                            .graphicsLayer {
                                val p = miniCompactShiftState.value
                                val s = lerp(1f, 0.84f, p)
                                scaleX = s
                                scaleY = s
                                transformOrigin = TransformOrigin(1f, 1f)
                                translationY = dismiss.value + p * 18.dp.toPx()
                                alpha = (if (showPlayer) 0f else 1f) * (1f - (dismiss.value / (dismissDistance * 1.6f)).coerceIn(0f, 1f))
                            },
                    )
                }
            }

            val selectTab: (Tab) -> Unit = { selected ->
                navBarCompact = false
                when {
                    selected == tab && openSearch -> openSearch = false
                    selected == tab && openChannel != null -> openChannel = null
                    selected == tab && openPlaylist != null -> openPlaylist = null
                    selected == tab && openAllSubscriptions -> openAllSubscriptions = false
                    selected == tab -> scrollToTop[selected] = (scrollToTop[selected] ?: 0) + 1
                    else -> {
                        openPlaylist = null
                        openChannel = null
                        openAllSubscriptions = false
                        openSearch = false
                        tab = selected
                    }
                }
            }

            val showBottomBar = !openSettings && shortsEntry == null && !pip.active && (tab != Tab.Shorts || !isShortsCommentsOpen)
            AnimatedVisibility(
                visible = showBottomBar,
                enter = slideInVertically(tween(200, easing = FastOutSlowInEasing)) { it } + fadeIn(tween(130)),
                exit = slideOutVertically(tween(170, easing = FastOutSlowInEasing)) { it } + fadeOut(tween(110)),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(start = 16.dp, end = 16.dp, bottom = stackBottom + NavLift)
                    .widthIn(max = NavWidth)
                    .fillMaxWidth(),
            ) {
                LiquidBottomBar(
                    selectedTabIndex = { Tab.entries.indexOf(tab).coerceAtLeast(0) },
                    onTabSelected = { index -> Tab.entries.getOrNull(index)?.let(selectTab) },
                    backdrop = pageBackdrop,
                    isDarkSurface = tab == Tab.Shorts,
                    compact = isNavCompact,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Tab.entries.forEach { t ->
                        LiquidNavTab(t, t == tab, isDarkSurface = tab == Tab.Shorts) { selectTab(t) }
                    }
                }
            }

            shortsEntry?.let { entry ->
                Box(Modifier.fillMaxSize().background(Color.Black)) {
                    ShortsScreen(
                        onBack = { shortsEntry = null },
                        onSignIn = { signingIn = true },
                        onSearch = { openSearch = true },
                        bottomInset = 12.dp,
                        startItem = entry,
                        active = openChannel == null && !openSearch,
                        onOpenChannel = { url ->
                            shortsEntry = null
                            player.expanded = false
                            if (channelState?.url != url) channelState = ChannelState(url, scope)
                            openChannel = url
                        },
                    )
                }
            }

            val needsPlayerBackdrop = glassEnabled && (
                player.sheet == PlayerSheet.Settings ||
                    player.sheet == PlayerSheet.Speed ||
                    player.sheet == PlayerSheet.Audio
                )

            if (showFullscreen) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .then(if (needsPlayerBackdrop) Modifier.layerBackdrop(playerBackdrop) else Modifier),
                ) {
                    FullscreenPlayer(player, onExit = { exitFullscreen() })
                }
            } else if (showPlayer) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .then(if (needsPlayerBackdrop) Modifier.layerBackdrop(playerBackdrop) else Modifier),
                ) {
                    PlayerScreen(
                        player, morph,
                        onOpen = player::open,
                        onCollapse = { player.expanded = false },
                        onFullscreen = { toggleFullscreen() },
                        onSignIn = { signingIn = true },
                    )
                }
            }

            if (signingIn) {
                SignInScreen(
                    onDone = {
                        signingIn = false
                        lib.reset()
                        lib.home.refresh()
                        lib.loadChannels()
                        player.refreshAccountState()
                    },
                    onCancel = { signingIn = false },
                )
            }

            when (player.sheet) {
                PlayerSheet.Quality -> QualitySheet(player, onDismiss = { player.sheet = null })
                PlayerSheet.Subtitles -> SubtitlesSheet(player, onDismiss = { player.sheet = null })
                PlayerSheet.Settings -> Unit
                PlayerSheet.Comments -> Unit
                PlayerSheet.Queue -> QueueSheet(player, onDismiss = { player.sheet = null })
                PlayerSheet.Speed -> Unit
                PlayerSheet.Audio -> Unit
                null -> Unit
            }

            AnimatedVisibility(
                visible = player.sheet == PlayerSheet.Settings,
                enter = fadeIn(tween(160, easing = FastOutSlowInEasing)),
                exit = fadeOut(tween(130)),
            ) {
                PlayerSettingsSheet(player, playerBackdrop, onDismiss = { player.sheet = null })
            }

            AnimatedVisibility(
                visible = player.sheet == PlayerSheet.Speed,
                enter = fadeIn(tween(160, easing = FastOutSlowInEasing)),
                exit = fadeOut(tween(130)),
            ) {
                SpeedSheet(player, playerBackdrop, onDismiss = { player.sheet = null })
            }

            AnimatedVisibility(
                visible = player.sheet == PlayerSheet.Audio,
                enter = fadeIn(tween(160, easing = FastOutSlowInEasing)),
                exit = fadeOut(tween(130)),
            ) {
                AudioTrackSheet(player, playerBackdrop, onDismiss = { player.sheet = null })
            }

            player.downloadFor?.let { video ->
                DownloadQualitySheet(
                    video = video,
                    onDownloadStarted = { msg ->
                        downloadingVideo = video
                        downloadBannerDismissed = false
                        downloadNotice = msg
                    },
                    onDismiss = { player.downloadFor = null },
                )
            }

            val showDownloadPill = (Downloads.busy || downloadNotice != null) && !downloadBannerDismissed && !showFullscreen
            AnimatedVisibility(
                visible = showDownloadPill,
                enter = slideInVertically(tween(220, easing = FastOutSlowInEasing)) { it } + fadeIn(),
                exit = slideOutVertically(tween(170, easing = FastOutSlowInEasing)) { it } + fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = navTop + (if (hasMini) MiniHeight + MiniGap else 0.dp) + 8.dp)
                    .padding(horizontal = 16.dp)
                    .widthIn(max = NavWidth)
                    .fillMaxWidth(),
            ) {
                LiquidDownloadProgressPill(
                    video = downloadingVideo,
                    busy = Downloads.busy,
                    progress = Downloads.progress,
                    statusMessage = downloadNotice,
                    backdrop = pageBackdrop,
                    onOpenDownloads = {
                        tab = Tab.Downloads
                        if (showPlayer) player.expanded = false
                    },
                    onDismiss = {
                        downloadBannerDismissed = true
                        downloadNotice = null
                    },
                )
            }

            optionsFor?.let { video -> VideoOptionsSheet(video, player, onDismiss = { optionsFor = null }) }

            if (!showPlayer) {
                QueueMessage(player, Modifier.align(Alignment.BottomCenter).padding(bottom = navTop + (if (hasMini) MiniHeight + MiniGap else 0.dp) + 12.dp))
            }

            if (pip.active) {
                Box(Modifier.fillMaxSize().background(Color.Black)) {
                    sharedSurface(Modifier.fillMaxSize().aspectFit(player.videoAspect))
                }
            }

            UpdateOverlay(updateState, pageBackdrop)
        }
    }
}

@Composable
private fun LiquidDownloadProgressPill(
    video: VideoItem?,
    busy: Boolean,
    progress: Float,
    statusMessage: String?,
    backdrop: Backdrop,
    onOpenDownloads: () -> Unit,
    onDismiss: () -> Unit,
) {
    val c = MaterialTheme.colorScheme
    val dark = isSystemInDarkTheme() || ThemeSettings.mode == "dark" || ThemeSettings.mode == "amoled"
    val shape = RoundedCornerShape(16.dp)
    val pct = if (busy) (progress.coerceIn(0f, 1f) * 100f).roundToInt() else 100
    val tint = if (dark) Color(0xFF1A1C22).copy(alpha = 0.64f) else Color(0xFFF5F6FA).copy(alpha = 0.74f)
    val spec = glassSpec(
        shape = shape,
        tint = tint,
        blur = 18.dp,
        refractionHeight = 14.dp,
        refractionAmount = 18.dp,
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .liquidGlass(backdrop, spec)
            .clickable(onClick = onOpenDownloads),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 10.dp, end = 10.dp, top = 8.dp, bottom = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Thumbnail(
                url = video?.thumbnail,
                modifier = Modifier.size(width = 64.dp, height = 38.dp),
                radius = 8,
                videoId = video?.id,
            )
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = video?.title?.ifBlank { null } ?: "Downloading media",
                        color = c.onSurface,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "$pct%",
                        color = c.onSurface,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                    )
                }
                Spacer(Modifier.height(3.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = if (busy) (statusMessage ?: "Downloading...") else (statusMessage ?: "Download complete"),
                        color = c.onSurfaceVariant,
                        fontSize = 11.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(c.onSurface.copy(alpha = 0.14f))
                            .clickable(onClick = onDismiss),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Rounded.Close,
                            contentDescription = "Dismiss",
                            tint = c.onSurfaceVariant,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(2.5.dp)
                .background(c.onSurface.copy(alpha = 0.12f)),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(if (busy) progress.coerceIn(0.03f, 1f) else 1f)
                    .fillMaxHeight()
                    .background(Color(0xFF3EA6FF)),
            )
        }
    }
}

@Composable
private fun QueueMessage(player: PlayerState, modifier: Modifier) {
    val message = player.actionMessage ?: return
    LaunchedEffect(message) {
        delay(2_000)
        player.actionMessage = null
    }
    val c = MaterialTheme.colorScheme
    Box(modifier.clip(RoundedCornerShape(50)).background(c.inverseSurface).padding(horizontal = 18.dp, vertical = 11.dp)) {
        Text(message, color = c.inverseOnSurface, fontWeight = FontWeight.Bold, fontSize = 13.sp)
    }
}

@Composable
private fun NavPill(selected: Tab, onSelect: (Tab) -> Unit, modifier: Modifier = Modifier) {
    val c = MaterialTheme.colorScheme
    val view = LocalView.current
    val reduced = rememberReducedMotion()
    val shape = RoundedCornerShape(32.dp)

    Surface(
        modifier = modifier
            .widthIn(max = NavWidth)
            .height(NavHeight)
            .fillMaxWidth()
            .shadow(
                elevation = 16.dp,
                shape = shape,
                clip = false,
                ambientColor = Color.Black.copy(alpha = 0.20f),
                spotColor = Color.Black.copy(alpha = 0.30f),
            ),
        shape = shape,
        color = c.surfaceContainerHigh,
        tonalElevation = 6.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 6.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Tab.entries.forEach { t ->
                val active = t == selected
                val contentColor by animateColorAsState(
                    if (active) c.onSurface else c.onSurfaceVariant,
                    animationSpec = tween(180),
                    label = "tabContentColor",
                )
                val pillColor by animateColorAsState(
                    if (active) c.onSurface.copy(alpha = 0.12f) else Color.Transparent,
                    animationSpec = tween(180),
                    label = "tabPillColor",
                )
                val iconScale by animateFloatAsState(
                    if (active) 1.08f else 1.0f,
                    animationSpec = if (reduced) snap() else spring(dampingRatio = 0.65f, stiffness = 450f),
                    label = "iconScale",
                )
                val interaction = remember(t) { MutableInteractionSource() }

                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable(interactionSource = interaction, indication = null) {
                            runCatching { view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK) }
                            onSelect(t)
                        },
                    shape = RoundedCornerShape(24.dp),
                    color = pillColor,
                    contentColor = contentColor,
                ) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            modifier = Modifier.padding(top = 2.5.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Icon(
                                if (active) t.selectedIcon else t.icon,
                                contentDescription = t.label,
                                tint = contentColor,
                                modifier = Modifier
                                    .size(22.dp)
                                    .graphicsLayer {
                                        scaleX = iconScale
                                        scaleY = iconScale
                                    },
                            )
                            Text(
                                t.label,
                                color = contentColor,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                fontSize = 10.sp,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                }
            }
        }
    }
}

internal data class YouTubeLinkTarget(val videoId: String, val isShort: Boolean)

internal fun parseIncomingIntent(intent: Intent?): YouTubeLinkTarget? {
    if (intent == null) return null
    val raw = when (intent.action) {
        Intent.ACTION_SEND -> intent.getStringExtra(Intent.EXTRA_TEXT)
        Intent.ACTION_VIEW -> intent.dataString
        else -> intent.dataString ?: intent.getStringExtra(Intent.EXTRA_TEXT)
    } ?: return null
    return parseYouTubeLink(raw)
}

internal fun parseYouTubeLink(text: String): YouTubeLinkTarget? {
    if (text.isBlank()) return null
    val urlRegex = Regex("""(?i)\b(?:https?://|vnd\.youtube:)?(?:(?:www\.|m\.)?youtube\.com/(?:watch\?(?:.*&)?v=|shorts/|live/|embed/|v/)|youtu\.be/)([\w-]{11})""")
    val match = urlRegex.find(text)
    if (match != null) {
        val videoId = match.groupValues[1]
        val isShort = text.contains("/shorts/", ignoreCase = true)
        return YouTubeLinkTarget(videoId, isShort)
    }
    if (text.matches(Regex("""^[\w-]{11}$"""))) {
        return YouTubeLinkTarget(text, false)
    }
    return null
}

@Composable
private fun SunilSonuLiquidGlassSplash() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var mounted by remember { mutableStateOf(true) }
    if (!mounted) return

    val overlayAlpha = remember { Animatable(1f) }
    val portalScale = remember { Animatable(1f) }
    val cardScale = remember { Animatable(0.76f) }
    val cardAlpha = remember { Animatable(0f) }
    val cardTiltX = remember { Animatable(14f) }
    val logoScale = remember { Animatable(0.35f) }
    val sonarRadius = remember { Animatable(0.45f) }
    val sonarAlpha = remember { Animatable(0.85f) }
    val welcomeAlpha = remember { Animatable(0f) }
    val welcomeOffsetY = remember { Animatable(14f) }
    val nameAlpha = remember { Animatable(0f) }
    val nameOffsetY = remember { Animatable(22f) }
    val dividerProgress = remember { Animatable(0f) }
    val brandAlpha = remember { Animatable(0f) }
    val brandScale = remember { Animatable(0.82f) }
    val pillAlpha = remember { Animatable(0f) }
    val pillOffsetY = remember { Animatable(14f) }

    val infinite = rememberInfiniteTransition(label = "splash_ambient")
    val ringRotation by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "halo_rotation",
    )
    val shimmerShift by infinite.animateFloat(
        initialValue = -1.2f,
        targetValue = 2.2f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "glass_shimmer",
    )
    val orbPhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 6.283185f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "orb_phase",
    )
    val eqPulse by infinite.animateFloat(
        initialValue = 0.35f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 520, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "eq_pulse",
    )

    val appIconBitmap = remember {
        runCatching {
            val drawable = context.packageManager.getApplicationIcon(context.applicationInfo)
            val w = drawable.intrinsicWidth.coerceIn(128, 256)
            val h = drawable.intrinsicHeight.coerceIn(128, 256)
            val bmp = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888)
            val canvas = android.graphics.Canvas(bmp)
            drawable.setBounds(0, 0, canvas.width, canvas.height)
            drawable.draw(canvas)
            bmp.asImageBitmap()
        }.getOrNull()
    }

    suspend fun dismissSmoothly() = coroutineScope {
        launch {
            portalScale.animateTo(1.13f, tween(420, easing = FastOutSlowInEasing))
        }
        overlayAlpha.animateTo(0f, tween(380, easing = FastOutSlowInEasing))
        mounted = false
    }

    LaunchedEffect(Unit) {
        launch { cardAlpha.animateTo(1f, tween(340, easing = FastOutSlowInEasing)) }
        launch {
            cardScale.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = 0.72f,
                    stiffness = Spring.StiffnessLow,
                ),
            )
        }
        launch {
            cardTiltX.animateTo(
                targetValue = 0f,
                animationSpec = spring(
                    dampingRatio = 0.78f,
                    stiffness = Spring.StiffnessLow,
                ),
            )
        }

        delay(110)
        launch {
            logoScale.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessLow,
                ),
            )
        }
        launch { sonarRadius.animateTo(1.65f, tween(950, easing = FastOutSlowInEasing)) }
        launch { sonarAlpha.animateTo(0f, tween(950, easing = FastOutSlowInEasing)) }

        delay(220)
        launch { welcomeAlpha.animateTo(1f, tween(320, easing = FastOutSlowInEasing)) }
        launch { welcomeOffsetY.animateTo(0f, tween(340, easing = FastOutSlowInEasing)) }

        delay(140)
        launch { nameAlpha.animateTo(1f, tween(380, easing = FastOutSlowInEasing)) }
        launch {
            nameOffsetY.animateTo(
                targetValue = 0f,
                animationSpec = spring(dampingRatio = 0.76f, stiffness = Spring.StiffnessMediumLow),
            )
        }

        delay(160)
        launch { dividerProgress.animateTo(1f, tween(420, easing = FastOutSlowInEasing)) }

        delay(120)
        launch { brandAlpha.animateTo(1f, tween(340, easing = FastOutSlowInEasing)) }
        launch {
            brandScale.animateTo(
                targetValue = 1f,
                animationSpec = spring(dampingRatio = 0.68f, stiffness = Spring.StiffnessMediumLow),
            )
        }

        delay(140)
        launch { pillAlpha.animateTo(1f, tween(340, easing = FastOutSlowInEasing)) }
        launch { pillOffsetY.animateTo(0f, tween(340, easing = FastOutSlowInEasing)) }

        delay(1050)
        dismissSmoothly()
    }

    val royalGold = Color(0xFFFFD166)
    val warmGold = Color(0xFFD4AF37)
    val crimsonRed = Color(0xFFFF1E42)
    val deepRuby = Color(0xFF8E0E24)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                alpha = overlayAlpha.value
                scaleX = portalScale.value
                scaleY = portalScale.value
            }
            .background(Color(0xFF05060A))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) {
                scope.launch { dismissSmoothly() }
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            if (w < 4f || h < 4f) return@Canvas
            val cx = w * 0.5f
            val cy = h * 0.46f

            val goldOffsetX = cos(orbPhase) * (w * 0.22f)
            val goldOffsetY = sin(orbPhase) * (h * 0.14f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        royalGold.copy(alpha = 0.22f),
                        warmGold.copy(alpha = 0.08f),
                        Color.Transparent,
                    ),
                    center = Offset(cx - w * 0.14f + goldOffsetX, cy - h * 0.12f + goldOffsetY),
                    radius = (w * 0.65f).coerceAtLeast(1f),
                ),
                radius = (w * 0.65f).coerceAtLeast(1f),
                center = Offset(cx - w * 0.14f + goldOffsetX, cy - h * 0.12f + goldOffsetY),
            )

            val redOffsetX = sin(orbPhase * 0.9f) * (w * 0.24f)
            val redOffsetY = cos(orbPhase * 0.9f) * (h * 0.15f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        crimsonRed.copy(alpha = 0.28f),
                        deepRuby.copy(alpha = 0.12f),
                        Color.Transparent,
                    ),
                    center = Offset(cx + w * 0.16f + redOffsetX, cy + h * 0.14f + redOffsetY),
                    radius = (w * 0.72f).coerceAtLeast(1f),
                ),
                radius = (w * 0.72f).coerceAtLeast(1f),
                center = Offset(cx + w * 0.16f + redOffsetX, cy + h * 0.14f + redOffsetY),
            )

            val particleSeeds = listOf(
                0.15f to 0.22f, 0.82f to 0.18f, 0.24f to 0.76f,
                0.78f to 0.72f, 0.12f to 0.52f, 0.88f to 0.48f,
                0.42f to 0.16f, 0.60f to 0.84f, 0.34f to 0.30f, 0.68f to 0.66f,
            )
            particleSeeds.forEachIndexed { idx, (px, py) ->
                val drift = ((orbPhase / 6.283185f) + idx * 0.17f) % 1f
                val x = w * px + sin(orbPhase + idx) * 14.dp.toPx()
                val y = h * ((py - drift * 0.18f + 1f) % 1f)
                val pColor = if (idx % 2 == 0) royalGold else crimsonRed
                val pAlpha = (sin(drift * 3.14159f) * 0.55f).coerceIn(0f, 0.55f)
                drawCircle(
                    color = pColor.copy(alpha = pAlpha),
                    radius = if (idx % 3 == 0) 2.6.dp.toPx() else 1.7.dp.toPx(),
                    center = Offset(x, y),
                )
            }
        }

        val glassShape = RoundedCornerShape(38.dp)
        Box(
            modifier = Modifier
                .padding(horizontal = 28.dp)
                .widthIn(min = 290.dp, max = 350.dp)
                .graphicsLayer {
                    scaleX = cardScale.value
                    scaleY = cardScale.value
                    alpha = cardAlpha.value
                    rotationX = cardTiltX.value
                    cameraDistance = 18f * density
                }
                .shadow(
                    elevation = 32.dp,
                    shape = glassShape,
                    ambientColor = crimsonRed.copy(alpha = 0.32f),
                    spotColor = royalGold.copy(alpha = 0.28f),
                )
                .clip(glassShape)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFF1A151C).copy(alpha = 0.86f),
                            Color(0xFF110D13).copy(alpha = 0.90f),
                            Color(0xFF1E0B12).copy(alpha = 0.88f),
                        )
                    )
                )
                .border(
                    width = 1.5.dp,
                    brush = Brush.linearGradient(
                        colors = listOf(
                            royalGold.copy(alpha = 0.72f),
                            Color.White.copy(alpha = 0.42f),
                            crimsonRed.copy(alpha = 0.78f),
                        )
                    ),
                    shape = glassShape,
                ),
        ) {
            Canvas(modifier = Modifier.matchParentSize()) {
                if (size.width < 4f || size.height < 4f) return@Canvas
                val bandStart = size.width * shimmerShift
                drawRect(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color.White.copy(alpha = 0.09f),
                            royalGold.copy(alpha = 0.07f),
                            Color.Transparent,
                        ),
                        start = Offset(bandStart - size.width * 0.45f, 0f),
                        end = Offset(bandStart + size.width * 0.45f, size.height),
                    )
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 28.dp, vertical = 38.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Box(
                    modifier = Modifier.size(124.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        if (size.minDimension < 4f) return@Canvas
                        val center = Offset(size.width / 2f, size.height / 2f)
                        val baseR = size.minDimension * 0.39f

                        if (sonarAlpha.value > 0.01f) {
                            drawCircle(
                                color = royalGold.copy(alpha = sonarAlpha.value * 0.55f),
                                radius = baseR * sonarRadius.value,
                                center = center,
                                style = Stroke(width = 2.dp.toPx()),
                            )
                        }

                        rotate(degrees = ringRotation, pivot = center) {
                            drawCircle(
                                brush = Brush.sweepGradient(
                                    colors = listOf(
                                        royalGold,
                                        crimsonRed,
                                        Color.White.copy(alpha = 0.92f),
                                        warmGold,
                                        crimsonRed,
                                        royalGold,
                                    ),
                                    center = center,
                                ),
                                radius = size.minDimension * 0.455f,
                                center = center,
                                style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round),
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .size(96.dp)
                            .graphicsLayer {
                                scaleX = logoScale.value
                                scaleY = logoScale.value
                            }
                            .clip(CircleShape)
                            .background(Color(0xFF141114))
                            .border(1.5.dp, Color.White.copy(alpha = 0.65f), CircleShape)
                            .padding(6.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (appIconBitmap != null) {
                            Image(
                                bitmap = appIconBitmap,
                                contentDescription = "Sunil Sonu SSYouTube",
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(CircleShape),
                            )
                        }
                    }
                }

                Spacer(Modifier.height(22.dp))

                Text(
                    text = "WELCOME TO",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = royalGold.copy(alpha = 0.90f),
                    letterSpacing = 3.6.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.graphicsLayer {
                        alpha = welcomeAlpha.value
                        translationY = welcomeOffsetY.value
                    },
                )

                Spacer(Modifier.height(6.dp))

                Text(
                    text = "Sunil Sonu",
                    fontFamily = RoundedHeavy,
                    fontSize = 31.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    letterSpacing = 0.4.sp,
                    modifier = Modifier.graphicsLayer {
                        alpha = nameAlpha.value
                        translationY = nameOffsetY.value
                    },
                )

                Spacer(Modifier.height(10.dp))

                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.56f * dividerProgress.value.coerceAtLeast(0.01f))
                        .height(2.5.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    royalGold,
                                    crimsonRed,
                                    Color.Transparent,
                                )
                            )
                        ),
                )

                Spacer(Modifier.height(12.dp))

                Row(
                    modifier = Modifier.graphicsLayer {
                        alpha = brandAlpha.value
                        scaleX = brandScale.value
                        scaleY = brandScale.value
                    },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = 30.dp, height = 21.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(Color(0xFFFF0033), Color(0xFFD90429))
                                )
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "SSYouTube",
                        fontFamily = RoundedHeavy,
                        fontSize = 21.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        letterSpacing = 0.6.sp,
                    )
                }

                Spacer(Modifier.height(18.dp))

                Row(
                    modifier = Modifier
                        .graphicsLayer {
                            alpha = pillAlpha.value
                            translationY = pillOffsetY.value
                        }
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.08f))
                        .border(1.dp, royalGold.copy(alpha = 0.35f), CircleShape)
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        val bars = listOf(0.55f, 1.0f, 0.70f)
                        bars.forEachIndexed { idx, base ->
                            val h = (10f * (base * eqPulse + if (idx == 1) 0.25f else 0.15f)).coerceIn(4f, 12f)
                            Box(
                                modifier = Modifier
                                    .width(2.5.dp)
                                    .height(h.dp)
                                    .clip(CircleShape)
                                    .background(if (idx == 1) crimsonRed else royalGold),
                            )
                        }
                    }
                    Text(
                        text = "4K HDR · AD-FREE",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White.copy(alpha = 0.82f),
                        letterSpacing = 1.4.sp,
                    )
                }
            }
        }
    }
}
