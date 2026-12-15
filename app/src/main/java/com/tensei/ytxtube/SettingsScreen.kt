package com.tensei.ytxtube

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.WindowManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File

private const val DEVELOPER_TELEGRAM_URL = "https://t.me/Sunilsonuphotography"

@Composable
private fun isLightSettingsTheme(): Boolean =
    !isSystemInDarkTheme() && ThemeSettings.mode != "dark" && ThemeSettings.mode != "amoled"

@Composable
private fun isAmoledSettingsTheme(): Boolean = ThemeSettings.mode == "amoled"

private fun dropletLabelColor(isLight: Boolean, selected: Boolean): Color = when {
    isLight -> Color(0xFF12151C)
    selected -> Color(0xFFFFFFFF)
    else -> Color(0xFFE4ECF7)
}

private fun Modifier.auroraWaterDroplet(
    isLight: Boolean,
    accent: Color? = null,
    selected: Boolean = false,
): Modifier = drawWithCache {
    val radius = size.height / 2f
    val corner = CornerRadius(radius, radius)
    val minDim = size.minDimension.coerceAtLeast(1f)

    val bodyBrush = when {
        accent != null && isLight -> Brush.verticalGradient(
            0.0f to accent.copy(alpha = if (selected) 0.44f else 0.28f),
            0.48f to Color.White.copy(alpha = if (selected) 0.90f else 0.74f),
            1.0f to accent.copy(alpha = if (selected) 0.38f else 0.22f),
        )
        accent != null -> Brush.verticalGradient(
            0.0f to accent.copy(alpha = if (selected) 0.56f else 0.34f),
            0.48f to Color(0xFF1D2638).copy(alpha = 0.86f),
            1.0f to accent.copy(alpha = if (selected) 0.46f else 0.26f),
        )
        isLight -> Brush.verticalGradient(
            0.0f to Color.White.copy(alpha = 0.94f),
            0.46f to Color(0xFFF0F5FC).copy(alpha = 0.78f),
            0.84f to Color(0xFFD6E2F2).copy(alpha = 0.64f),
            1.0f to Color.White.copy(alpha = 0.90f),
        )
        else -> Brush.verticalGradient(
            0.0f to Color(0xFF34425C).copy(alpha = if (selected) 0.88f else 0.68f),
            0.48f to Color(0xFF1B2232).copy(alpha = 0.86f),
            0.86f to Color(0xFF111622).copy(alpha = 0.92f),
            1.0f to Color(0xFF2D3A52).copy(alpha = 0.78f),
        )
    }

    val topShine = Brush.radialGradient(
        colors = listOf(
            Color.White.copy(alpha = if (isLight) 0.96f else if (selected) 0.56f else 0.38f),
            Color.White.copy(alpha = if (isLight) 0.24f else 0.12f),
            Color.Transparent,
        ),
        center = Offset(size.width * 0.32f, size.height * 0.22f),
        radius = minDim * 0.54f,
    )

    val bottomCaustic = Brush.radialGradient(
        colors = listOf(
            (accent ?: Color(0xFF7CC8F8)).copy(alpha = if (isLight) 0.65f else if (selected) 0.48f else 0.28f),
            Color.Transparent,
        ),
        center = Offset(size.width * 0.62f, size.height * 0.86f),
        radius = minDim * 0.48f,
    )

    val rimBrush = Brush.verticalGradient(
        0.0f to Color.White.copy(alpha = if (isLight) 0.98f else if (selected) 0.78f else 0.52f),
        0.50f to (accent ?: Color(0xFF8CA4C4)).copy(alpha = if (isLight) 0.42f else 0.36f),
        1.0f to Color.White.copy(alpha = if (isLight) 0.92f else if (selected) 0.62f else 0.38f),
    )

    val topArcBrush = Brush.linearGradient(
        colors = listOf(
            Color.White.copy(alpha = if (isLight) 0.96f else if (selected) 0.78f else 0.55f),
            Color.White.copy(alpha = 0.0f),
        ),
        start = Offset(size.width * 0.16f, size.height * 0.14f),
        end = Offset(size.width * 0.75f, size.height * 0.52f),
    )

    val strokePx = if (selected) 1.55.dp.toPx() else 1.2.dp.toPx()
    val insetPx = 3.dp.toPx()

    onDrawBehind {
        drawRoundRect(brush = bodyBrush, cornerRadius = corner)
        drawRoundRect(brush = topShine, cornerRadius = corner)
        drawRoundRect(brush = bottomCaustic, cornerRadius = corner)
        drawRoundRect(brush = rimBrush, cornerRadius = corner, style = Stroke(width = strokePx))

        val arcW = (size.width - insetPx * 2f).coerceAtLeast(4f)
        val arcH = (size.height - insetPx * 2f).coerceAtLeast(4f)
        drawArc(
            brush = topArcBrush,
            startAngle = 195f,
            sweepAngle = 105f,
            useCenter = false,
            topLeft = Offset(insetPx, insetPx),
            size = Size(arcW, arcH),
            style = Stroke(width = 1.7.dp.toPx(), cap = StrokeCap.Round),
        )
    }
}

@Composable
private fun Modifier.pastelAuroraCard(
    shape: RoundedCornerShape = RoundedCornerShape(22.dp),
): Modifier {
    val isLight = isLightSettingsTheme()
    val isAmoled = isAmoledSettingsTheme()
    val fillBrush = remember(isLight, isAmoled) {
        when {
            isLight -> Brush.horizontalGradient(
                0.0f to Color(0xFFBEE5F6).copy(alpha = 0.80f),
                0.52f to Color(0xFFE7ECF7).copy(alpha = 0.82f),
                1.0f to Color(0xFFF7D5E3).copy(alpha = 0.84f),
            )
            isAmoled -> Brush.horizontalGradient(
                0.0f to Color(0xFF122133).copy(alpha = 0.92f),
                0.52f to Color(0xFF141824).copy(alpha = 0.94f),
                1.0f to Color(0xFF281421).copy(alpha = 0.92f),
            )
            else -> Brush.horizontalGradient(
                0.0f to Color(0xFF1A2F46).copy(alpha = 0.88f),
                0.52f to Color(0xFF1E2436).copy(alpha = 0.90f),
                1.0f to Color(0xFF351D2E).copy(alpha = 0.88f),
            )
        }
    }
    val borderBrush = remember(isLight) {
        if (isLight) {
            Brush.verticalGradient(
                0.0f to Color.White.copy(alpha = 0.96f),
                1.0f to Color.White.copy(alpha = 0.62f),
            )
        } else {
            Brush.horizontalGradient(
                0.0f to Color(0xFF8ED8F8).copy(alpha = 0.36f),
                0.50f to Color.White.copy(alpha = 0.24f),
                1.0f to Color(0xFFF4A8C8).copy(alpha = 0.34f),
            )
        }
    }
    val shadowColor = Color.Black.copy(alpha = if (isLight) 0.12f else 0.34f)

    return this
        .shadow(
            elevation = if (isLight) 4.dp else 7.dp,
            shape = shape,
            ambientColor = shadowColor,
            spotColor = shadowColor,
        )
        .clip(shape)
        .background(fillBrush)
        .border(1.15.dp, borderBrush, shape)
}

private fun calculateCacheMb(context: Context): Long {
    val bytes = runCatching {
        fun dirSize(dir: File?): Long {
            if (dir == null || !dir.exists()) return 0L
            var total = 0L
            dir.listFiles()?.forEach { f ->
                total += if (f.isDirectory) dirSize(f) else f.length()
            }
            return total
        }
        dirSize(context.cacheDir) + dirSize(context.externalCacheDir)
    }.getOrDefault(0L)
    return bytes / (1024L * 1024L)
}

private fun openDeveloperTelegram(context: Context) {
    val uri = Uri.parse(DEVELOPER_TELEGRAM_URL)
    val telegramIntent = Intent(Intent.ACTION_VIEW, uri).apply {
        setPackage("org.telegram.messenger")
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching {
        context.startActivity(telegramIntent)
    }.recoverCatching {
        context.startActivity(
            Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }.onFailure {
        android.widget.Toast.makeText(context, "Telegram could not be opened", android.widget.Toast.LENGTH_SHORT).show()
    }
}

@Composable
private fun DropletTogglePill(
    label: String,
    enabled: Boolean,
    isLight: Boolean,
    onClick: () -> Unit,
) {
    val c = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (isLight) Color.Black.copy(alpha = 0.045f) else Color.White.copy(alpha = 0.07f))
            .clickable(interactionSource = null, indication = null, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = c.onSurface,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.width(8.dp))
        Box(
            modifier = Modifier
                .height(28.dp)
                .clip(CircleShape)
                .auroraWaterDroplet(
                    isLight = isLight,
                    accent = if (enabled) Color(0xFF39C2F0) else Color(0xFF8FA3B8),
                    selected = enabled,
                )
                .padding(horizontal = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = if (enabled) "ON" else "OFF",
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = dropletLabelColor(isLight, enabled),
            )
        }
    }
}

@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onSignIn: () -> Unit,
    onSignedOut: () -> Unit,
    onAccountSwitched: () -> Unit = {},
    contentPadding: PaddingValues = PaddingValues(0.dp),
    onCheckUpdate: () -> Unit = {},
) {
    val context = LocalContext.current
    val view = LocalView.current
    val c = MaterialTheme.colorScheme
    val isLight = isLightSettingsTheme()
    val isAmoled = isAmoledSettingsTheme()

    val screenBg = remember(isLight, isAmoled) {
        when {
            isLight -> Brush.verticalGradient(
                0.0f to Color(0xFFF2F4F8),
                0.45f to Color(0xFFF6F5F9),
                1.0f to Color(0xFFF9EFF4),
            )
            isAmoled -> Brush.verticalGradient(
                0.0f to Color(0xFF000000),
                1.0f to Color(0xFF05070B),
            )
            else -> Brush.verticalGradient(
                0.0f to Color(0xFF0D121B),
                0.50f to Color(0xFF10141F),
                1.0f to Color(0xFF16111B),
            )
        }
    }

    var themeExpanded by remember { mutableStateOf(true) }
    var refreshExpanded by remember { mutableStateOf(true) }
    var generalModExpanded by remember { mutableStateOf(false) }
    var languageExpanded by remember { mutableStateOf(false) }
    var storageExpanded by remember { mutableStateOf(false) }

    var themeMode by remember { mutableStateOf(ThemeSettings.mode) }
    var refreshHz by remember { mutableStateOf(RefreshRateSettings.targetHz) }
    var langCode by remember { mutableStateOf(LanguageSettings.currentCode) }
    var cacheMb by remember { mutableStateOf(calculateCacheMb(context)) }
    var systemFont by remember { mutableStateOf(ThemeSettings.useSystemFont) }
    var pipEnabled by remember { mutableStateOf(PipPref.enabled) }
    var liquidMini by remember { mutableStateOf(LiquidMiniPlayerPref.enabled) }
    var gesturesEnabled by remember {
        mutableStateOf(
            context.getSharedPreferences("player_prefs", Context.MODE_PRIVATE)
                .getBoolean("video_gestures", true)
        )
    }

    LaunchedEffect(Unit) {
        ThemeSettings.init(context)
        LanguageSettings.init(context)
        LiquidMiniPlayerPref.init(context)
        PipPref.init(context)
        themeMode = ThemeSettings.mode
        refreshHz = RefreshRateSettings.targetHz
        langCode = LanguageSettings.currentCode
        cacheMb = calculateCacheMb(context)
        systemFont = ThemeSettings.useSystemFont
        pipEnabled = PipPref.enabled
        liquidMini = LiquidMiniPlayerPref.enabled
    }

    fun applyRefreshRate(hz: Int) {
        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        refreshHz = hz
        context.getSharedPreferences("refresh_rate", Context.MODE_PRIVATE)
            .edit()
            .putInt("target_hz", hz)
            .apply()
        (context as? Activity)?.let { act ->
            RefreshRateSettings.applyToActivity(act)
            val win = act.window ?: return
            val lp: WindowManager.LayoutParams = win.attributes
            val disp = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                act.display
            } else {
                @Suppress("DEPRECATION")
                act.windowManager?.defaultDisplay
            }
            if (disp != null) {
                val modes = disp.supportedModes
                val desired = if (hz > 0) hz.toFloat() else modes.maxOfOrNull { it.refreshRate } ?: 90f
                val best = modes
                    .filter { it.physicalWidth == disp.mode.physicalWidth && it.physicalHeight == disp.mode.physicalHeight }
                    .minByOrNull { kotlin.math.abs(it.refreshRate - desired) }
                    ?: modes.minByOrNull { kotlin.math.abs(it.refreshRate - desired) }
                if (best != null) {
                    lp.preferredDisplayModeId = best.modeId
                    lp.preferredRefreshRate = best.refreshRate
                    win.attributes = lp
                }
            }
        }
    }

    fun applyThemeMode(mode: String) {
        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        themeMode = mode
        ThemeSettings.chooseMode(mode)
    }

    fun applyLanguage(code: String) {
        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        langCode = code
        LanguageSettings.choose(context, code)
    }

    fun clearAppCache() {
        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        context.cacheDir?.deleteRecursively()
        context.externalCacheDir?.deleteRecursively()
        cacheMb = calculateCacheMb(context)
        android.widget.Toast.makeText(context, "Cache cleared", android.widget.Toast.LENGTH_SHORT).show()
    }

    val versionName = remember(context) {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "2.3.191"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(screenBg)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .shadow(
                        elevation = 5.dp,
                        shape = CircleShape,
                        ambientColor = Color.Black.copy(alpha = 0.24f),
                        spotColor = Color.Black.copy(alpha = 0.24f),
                    )
                    .clip(CircleShape)
                    .auroraWaterDroplet(isLight = isLight, selected = true)
                    .clickable(interactionSource = null, indication = null) {
                        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                        onBack()
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = c.onSurface,
                    modifier = Modifier.size(21.dp),
                )
            }
            Spacer(Modifier.width(14.dp))
            Text(
                text = I18n.t("settings", "Settings"),
                fontFamily = RoundedHeavy,
                fontWeight = FontWeight.Bold,
                fontSize = 24.sp,
                letterSpacing = (-0.5).sp,
                color = c.onSurface,
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 6.dp,
                bottom = contentPadding.calculateBottomPadding() + 28.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(key = "account_card") {
                val profile = Account.profile
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .pastelAuroraCard()
                        .clickable(interactionSource = null, indication = null) {
                            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                            if (profile == null) onSignIn()
                            else {
                                Account.signOut()
                                onSignedOut()
                            }
                        }
                        .padding(horizontal = 14.dp, vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(c.onSurface.copy(alpha = 0.12f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (profile != null) {
                            ChannelAvatar(profile.avatar, profile.name, size = 40)
                        } else {
                            Icon(
                                Icons.Rounded.AccountCircle,
                                contentDescription = null,
                                tint = c.onSurfaceVariant,
                                modifier = Modifier.size(28.dp),
                            )
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = profile?.name ?: "YouTube account",
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = c.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = if (profile != null) (profile.handle ?: "Signed in") else "Sign in to sync your account",
                            fontSize = 12.5.sp,
                            color = c.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .shadow(
                                elevation = 5.dp,
                                shape = CircleShape,
                                ambientColor = Color(0xFFFF3B5C).copy(alpha = 0.28f),
                                spotColor = Color(0xFFFF3B5C).copy(alpha = 0.28f),
                            )
                            .clip(CircleShape)
                            .auroraWaterDroplet(
                                isLight = isLight,
                                accent = Color(0xFFFF4D6D),
                                selected = true,
                            )
                            .padding(horizontal = 16.dp, vertical = 9.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = if (profile == null) "Sign in" else I18n.t("sign_out", "Sign out"),
                            color = when {
                                profile == null && isLight -> Color(0xFFE01E46)
                                profile == null -> Color(0xFFFF8FA3)
                                else -> dropletLabelColor(isLight, selected = true)
                            },
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                        )
                    }
                }
            }

            item(key = "customization_section") {
                Text(
                    text = I18n.t("customization", "Customization"),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = c.onSurface,
                    modifier = Modifier.padding(top = 4.dp, bottom = 2.dp),
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .pastelAuroraCard()
                        .padding(horizontal = 14.dp, vertical = 13.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(interactionSource = null, indication = null) {
                                view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                themeExpanded = !themeExpanded
                            },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(c.onSurface.copy(alpha = 0.10f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Rounded.Palette,
                                contentDescription = null,
                                tint = c.onSurface,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                I18n.t("appearance_theme", "Appearance & Theme"),
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                color = c.onSurface,
                            )
                            Text(
                                I18n.t("appearance_sub", "Theme mode, color palette and UI style"),
                                fontSize = 12.5.sp,
                                color = c.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Icon(
                            if (themeExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = null,
                            tint = c.onSurface,
                            modifier = Modifier.size(22.dp),
                        )
                    }

                    AnimatedVisibility(
                        visible = themeExpanded,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut(),
                    ) {
                        val modes = listOf(
                            "system" to I18n.t("theme_system", "System"),
                            "light" to I18n.t("theme_light", "Light"),
                            "dark" to I18n.t("theme_dark", "Dark"),
                            "amoled" to I18n.t("theme_amoled", "AMOLED"),
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            modes.forEach { (id, label) ->
                                val active = themeMode == id
                                val pillAccent = when (id) {
                                    "system" -> Color(0xFF4FB6E8)
                                    "dark" -> Color(0xFF6B7C96)
                                    "amoled" -> Color(0xFFE58FB4)
                                    else -> Color(0xFF9AC5E8)
                                }
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(36.dp)
                                        .shadow(
                                            elevation = if (active) 5.dp else 2.dp,
                                            shape = CircleShape,
                                        )
                                        .clip(CircleShape)
                                        .auroraWaterDroplet(
                                            isLight = isLight,
                                            accent = if (active) pillAccent else null,
                                            selected = active,
                                        )
                                        .clickable(interactionSource = null, indication = null) {
                                            applyThemeMode(id)
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = label,
                                        fontSize = 12.sp,
                                        fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold,
                                        color = dropletLabelColor(isLight, active),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item(key = "display_section") {
                Text(
                    text = "Display & Smoothness",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = c.onSurface,
                    modifier = Modifier.padding(top = 4.dp, bottom = 2.dp),
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .pastelAuroraCard()
                        .padding(horizontal = 14.dp, vertical = 13.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(interactionSource = null, indication = null) {
                                view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                refreshExpanded = !refreshExpanded
                            },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(c.onSurface.copy(alpha = 0.10f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Rounded.Refresh,
                                contentDescription = null,
                                tint = c.onSurface,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                "Refresh Rate (60 / 90 / 120 Hz)",
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                color = c.onSurface,
                            )
                            Text(
                                if (refreshHz > 0) "Active: ${refreshHz} Hz (Locked Smooth)" else "Active: Auto (Max Smooth)",
                                fontSize = 12.5.sp,
                                color = c.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Icon(
                            if (refreshExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = null,
                            tint = c.onSurface,
                            modifier = Modifier.size(22.dp),
                        )
                    }

                    AnimatedVisibility(
                        visible = refreshExpanded,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut(),
                    ) {
                        val rates = listOf(
                            0 to "Auto",
                            60 to "60 Hz",
                            90 to "90 Hz",
                            120 to "120 Hz",
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            rates.forEach { (hz, label) ->
                                val active = refreshHz == hz
                                val pillAccent = when (hz) {
                                    0 -> Color(0xFF56C1EC)
                                    60 -> Color(0xFF9EB3C8)
                                    90 -> Color(0xFFD5B8E8)
                                    120 -> Color(0xFF39C2F0)
                                    else -> null
                                }
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(36.dp)
                                        .shadow(
                                            elevation = if (active) 6.dp else 2.dp,
                                            shape = CircleShape,
                                        )
                                        .clip(CircleShape)
                                        .auroraWaterDroplet(
                                            isLight = isLight,
                                            accent = if (active) pillAccent else null,
                                            selected = active,
                                        )
                                        .clickable(interactionSource = null, indication = null) {
                                            applyRefreshRate(hz)
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = label,
                                        fontSize = 12.sp,
                                        fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold,
                                        color = dropletLabelColor(isLight, active),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item(key = "quality_section") {
                VideoAndShortsQualitySection(isLight = isLight)
            }

            item(key = "general_mod_section") {
                Text(
                    text = I18n.t("player_interface", "Player & Interface"),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = c.onSurface,
                    modifier = Modifier.padding(top = 4.dp, bottom = 2.dp),
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .pastelAuroraCard()
                        .padding(horizontal = 14.dp, vertical = 13.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(interactionSource = null, indication = null) {
                                view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                generalModExpanded = !generalModExpanded
                            },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(c.onSurface.copy(alpha = 0.10f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Rounded.Tune,
                                contentDescription = null,
                                tint = c.onSurface,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                I18n.t("general_modification", "General Modification"),
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                color = c.onSurface,
                            )
                            Text(
                                I18n.t("general_modification_sub", "Font, gestures, quality & downloads"),
                                fontSize = 12.5.sp,
                                color = c.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Icon(
                            if (generalModExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = null,
                            tint = c.onSurface,
                            modifier = Modifier.size(22.dp),
                        )
                    }

                    AnimatedVisibility(
                        visible = generalModExpanded,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut(),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            DropletTogglePill(
                                label = I18n.t("use_system_font", "Use System Font"),
                                enabled = systemFont,
                                isLight = isLight,
                                onClick = {
                                    view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                    systemFont = !systemFont
                                    ThemeSettings.updateUseSystemFont(systemFont)
                                },
                            )
                            DropletTogglePill(
                                label = I18n.t("video_gestures", "Video gestures"),
                                enabled = gesturesEnabled,
                                isLight = isLight,
                                onClick = {
                                    view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                    gesturesEnabled = !gesturesEnabled
                                    context.getSharedPreferences("player_prefs", Context.MODE_PRIVATE)
                                        .edit()
                                        .putBoolean("video_gestures", gesturesEnabled)
                                        .apply()
                                },
                            )
                            DropletTogglePill(
                                label = I18n.t("enable_pip", "Picture-in-Picture (PiP)"),
                                enabled = pipEnabled,
                                isLight = isLight,
                                onClick = {
                                    view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                    pipEnabled = !pipEnabled
                                    PipPref.set(context, pipEnabled)
                                },
                            )
                            DropletTogglePill(
                                label = I18n.t("enable_liquid_mini_player", "Enable Liquid Mini Player"),
                                enabled = liquidMini,
                                isLight = isLight,
                                onClick = {
                                    view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                    liquidMini = !liquidMini
                                    LiquidMiniPlayerPref.set(context, liquidMini)
                                },
                            )
                        }
                    }
                }
            }

            item(key = "language_section") {
                Text(
                    text = I18n.t("language_section", "Language"),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = c.onSurface,
                    modifier = Modifier.padding(top = 4.dp, bottom = 2.dp),
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .pastelAuroraCard()
                        .padding(horizontal = 14.dp, vertical = 13.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(interactionSource = null, indication = null) {
                                view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                languageExpanded = !languageExpanded
                            },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(c.onSurface.copy(alpha = 0.10f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Rounded.Language,
                                contentDescription = null,
                                tint = c.onSurface,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                I18n.t("language", "Language"),
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                color = c.onSurface,
                            )
                            Text(
                                LanguageSettings.currentDisplay(),
                                fontSize = 12.5.sp,
                                color = c.onSurfaceVariant,
                            )
                        }
                        Icon(
                            if (languageExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = null,
                            tint = c.onSurface,
                            modifier = Modifier.size(22.dp),
                        )
                    }

                    AnimatedVisibility(
                        visible = languageExpanded,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut(),
                    ) {
                        val langs = listOf(
                            "auto" to "Auto",
                            "en" to "English",
                            "hi" to "हिन्दी",
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            langs.forEach { (code, label) ->
                                val active = langCode == code
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(34.dp)
                                        .clip(CircleShape)
                                        .auroraWaterDroplet(
                                            isLight = isLight,
                                            accent = if (active) Color(0xFF4FB6E8) else null,
                                            selected = active,
                                        )
                                        .clickable(interactionSource = null, indication = null) {
                                            applyLanguage(code)
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = label,
                                        fontSize = 12.sp,
                                        fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold,
                                        color = dropletLabelColor(isLight, active),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item(key = "storage_section") {
                Text(
                    text = I18n.t("data_storage", "Data & Storage"),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = c.onSurface,
                    modifier = Modifier.padding(top = 4.dp, bottom = 2.dp),
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .pastelAuroraCard()
                        .padding(horizontal = 14.dp, vertical = 13.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(interactionSource = null, indication = null) {
                                view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                storageExpanded = !storageExpanded
                            },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(c.onSurface.copy(alpha = 0.10f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Rounded.Storage,
                                contentDescription = null,
                                tint = c.onSurface,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                I18n.t("storage_usage", "Storage Usage"),
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                color = c.onSurface,
                            )
                            Text(
                                "Cache: ${cacheMb} MB · Tap to manage or clear",
                                fontSize = 12.5.sp,
                                color = c.onSurfaceVariant,
                            )
                        }
                        Icon(
                            if (storageExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = null,
                            tint = c.onSurface,
                            modifier = Modifier.size(22.dp),
                        )
                    }

                    AnimatedVisibility(
                        visible = storageExpanded,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(36.dp)
                                    .clip(CircleShape)
                                    .auroraWaterDroplet(
                                        isLight = isLight,
                                        accent = Color(0xFFFF4D6D),
                                        selected = true,
                                    )
                                    .clickable(interactionSource = null, indication = null) {
                                        clearAppCache()
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    "Clear Cache (${cacheMb} MB)",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = dropletLabelColor(isLight, selected = true),
                                )
                            }
                        }
                    }
                }
            }

            item(key = "about_section") {
                Text(
                    text = I18n.t("about", "About"),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = c.onSurface,
                    modifier = Modifier.padding(top = 4.dp, bottom = 2.dp),
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .pastelAuroraCard()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(interactionSource = null, indication = null) {
                                view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                android.widget.Toast.makeText(context, "SSYouTube v$versionName is up to date", android.widget.Toast.LENGTH_SHORT).show()
                            },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.Info, null, tint = c.onSurface, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(I18n.t("version", "Version"), fontWeight = FontWeight.Bold, fontSize = 14.sp, color = c.onSurface)
                            Text("SSYouTube $versionName", fontSize = 12.sp, color = c.onSurfaceVariant)
                        }
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(Color(0xFF134E2A))
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                        ) {
                            Text("• ${I18n.t("up_to_date", "Up to date")}", color = Color(0xFF8CF2B0), fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(interactionSource = null, indication = null) {
                                view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                onCheckUpdate()
                            },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.SystemUpdate, null, tint = c.onSurface, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(I18n.t("check_updates", "Check for updates"), fontWeight = FontWeight.Bold, fontSize = 14.sp, color = c.onSurface)
                            Text(I18n.t("check_updates_sub", "New GitHub releases install from inside the app"), fontSize = 12.sp, color = c.onSurfaceVariant)
                        }
                        Icon(Icons.Rounded.ExpandMore, null, tint = c.onSurfaceVariant, modifier = Modifier.size(20.dp))
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(interactionSource = null, indication = null) {
                                view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                openDeveloperTelegram(context)
                            },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.Code, null, tint = c.onSurface, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(I18n.t("developer", "Developer"), fontWeight = FontWeight.Bold, fontSize = 14.sp, color = c.onSurface)
                            Text("Sunil Sonu · Message on Telegram", fontSize = 12.sp, color = c.onSurfaceVariant)
                        }
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .auroraWaterDroplet(isLight = isLight, accent = Color(0xFF4FB6E8), selected = true)
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                        ) {
                            Text(
                                "Telegram",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = dropletLabelColor(isLight, selected = true),
                            )
                        }
                    }
                }
            }
        }
    }
}
