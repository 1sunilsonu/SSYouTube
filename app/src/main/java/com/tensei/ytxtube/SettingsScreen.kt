package com.tensei.ytxtube

import android.app.Activity
import android.content.Context
import android.content.Intent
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File

private fun isLightSettingsTheme(): Boolean =
    !isSystemInDarkTheme() && ThemeSettings.mode != "dark" && ThemeSettings.mode != "amoled"

private fun isAmoledSettingsTheme(): Boolean = ThemeSettings.mode == "amoled"

/**
 * GPU-cached 3D Convex Water Droplet Pill / Orb matching the reference UI
 * without any per-frame backdrop capture lag during scrolling.
 */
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
            0.0f to accent.copy(alpha = if (selected) 0.42f else 0.28f),
            0.48f to Color.White.copy(alpha = if (selected) 0.88f else 0.72f),
            1.0f to accent.copy(alpha = if (selected) 0.36f else 0.22f),
        )
        accent != null -> Brush.verticalGradient(
            0.0f to accent.copy(alpha = if (selected) 0.46f else 0.28f),
            0.55f to Color(0xFF141824).copy(alpha = 0.76f),
            1.0f to accent.copy(alpha = if (selected) 0.34f else 0.20f),
        )
        isLight -> Brush.verticalGradient(
            0.0f to Color.White.copy(alpha = 0.94f),
            0.46f to Color(0xFFF0F5FC).copy(alpha = 0.76f),
            0.84f to Color(0xFFD6E2F2).copy(alpha = 0.62f),
            1.0f to Color.White.copy(alpha = 0.90f),
        )
        else -> Brush.verticalGradient(
            0.0f to Color.White.copy(alpha = 0.28f),
            0.45f to Color.White.copy(alpha = 0.10f),
            0.85f to Color(0xFF0A0D14).copy(alpha = 0.40f),
            1.0f to Color.White.copy(alpha = 0.20f),
        )
    }

    val topShine = Brush.radialGradient(
        colors = listOf(
            Color.White.copy(alpha = if (isLight) 0.96f else 0.62f),
            Color.White.copy(alpha = if (isLight) 0.24f else 0.10f),
            Color.Transparent,
        ),
        center = Offset(size.width * 0.32f, size.height * 0.22f),
        radius = minDim * 0.52f,
    )

    val bottomCaustic = Brush.radialGradient(
        colors = listOf(
            (accent ?: Color.White).copy(alpha = if (isLight) 0.65f else 0.36f),
            Color.Transparent,
        ),
        center = Offset(size.width * 0.62f, size.height * 0.86f),
        radius = minDim * 0.46f,
    )

    val rimBrush = Brush.verticalGradient(
        0.0f to Color.White.copy(alpha = if (isLight) 0.98f else 0.72f),
        0.50f to (accent ?: Color(0xFF7D8FA8)).copy(alpha = if (isLight) 0.42f else 0.28f),
        1.0f to Color.White.copy(alpha = if (isLight) 0.92f else 0.56f),
    )

    val topArcBrush = Brush.linearGradient(
        colors = listOf(
            Color.White.copy(alpha = if (isLight) 0.96f else 0.76f),
            Color.White.copy(alpha = 0.0f),
        ),
        start = Offset(size.width * 0.16f, size.height * 0.14f),
        end = Offset(size.width * 0.75f, size.height * 0.52f),
    )

    val strokePx = if (selected) 1.6.dp.toPx() else 1.25.dp.toPx()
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
            style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round),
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
                0.0f to Color(0xFFBEE5F6).copy(alpha = 0.78f),
                0.52f to Color(0xFFE7ECF7).copy(alpha = 0.80f),
                1.0f to Color(0xFFF7D5E3).copy(alpha = 0.82f),
            )
            isAmoled -> Brush.horizontalGradient(
                0.0f to Color(0xFF101924).copy(alpha = 0.85f),
                0.55f to Color(0xFF141720).copy(alpha = 0.85f),
                1.0f to Color(0xFF24141D).copy(alpha = 0.85f),
            )
            else -> Brush.horizontalGradient(
                0.0f to Color(0xFF182838).copy(alpha = 0.76f),
                0.52f to Color(0xFF1E2230).copy(alpha = 0.76f),
                1.0f to Color(0xFF2F1D29).copy(alpha = 0.78f),
            )
        }
    }
    val borderBrush = remember(isLight) {
        Brush.verticalGradient(
            0.0f to Color.White.copy(alpha = if (isLight) 0.96f else 0.34f),
            1.0f to Color.White.copy(alpha = if (isLight) 0.62f else 0.12f),
        )
    }
    val shadowColor = Color.Black.copy(alpha = if (isLight) 0.12f else 0.28f)

    return this
        .shadow(
            elevation = if (isLight) 4.dp else 6.dp,
            shape = shape,
            ambientColor = shadowColor,
            spotColor = shadowColor,
        )
        .clip(shape)
        .background(fillBrush)
        .border(1.1.dp, borderBrush, shape)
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
            isAmoled -> Brush.verticalGradient(listOf(Color.Black, Color.Black))
            else -> Brush.verticalGradient(
                0.0f to Color(0xFF0C0F16),
                1.0f to Color(0xFF121017),
            )
        }
    }

    var themeExpanded by remember { mutableStateOf(true) }
    var refreshExpanded by remember { mutableStateOf(true) }
    var languageExpanded by remember { mutableStateOf(false) }
    var storageExpanded by remember { mutableStateOf(false) }

    var themeMode by remember { mutableStateOf(ThemeSettings.mode) }
    var refreshHz by remember { mutableStateOf(RefreshRateSettings.targetHz) }
    var langCode by remember { mutableStateOf(LanguageSettings.languageCode) }
    var cacheMb by remember { mutableStateOf(calculateCacheMb(context)) }

    LaunchedEffect(Unit) {
        runCatching { ThemeSettings.init(context) }
        runCatching { RefreshRateSettings.init(context) }
        runCatching { LanguageSettings.init(context) }
        themeMode = ThemeSettings.mode
        refreshHz = RefreshRateSettings.targetHz
        langCode = LanguageSettings.languageCode
        cacheMb = calculateCacheMb(context)
    }

    fun applyRefreshRate(hz: Int) {
        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        refreshHz = hz
        runCatching { RefreshRateSettings.updateTargetHz(hz) }
        (context as? Activity)?.let { act ->
            runCatching { RefreshRateSettings.applyToActivity(act) }
            runCatching {
                val win = act.window ?: return@runCatching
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
    }

    fun applyThemeMode(mode: String) {
        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        themeMode = mode
        runCatching { ThemeSettings.updateMode(mode) }
    }

    fun applyLanguage(code: String) {
        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        langCode = code
        runCatching { LanguageSettings.updateLanguage(code) }
    }

    fun clearAppCache() {
        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        runCatching {
            context.cacheDir?.deleteRecursively()
            context.externalCacheDir?.deleteRecursively()
        }
        cacheMb = calculateCacheMb(context)
        android.widget.Toast.makeText(context, "Cache cleared", android.widget.Toast.LENGTH_SHORT).show()
    }

    val versionName = remember(context) {
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "2.3.156"
        }.getOrDefault("2.3.156")
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(screenBg)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        // Top Header with 3D Water Droplet Back Button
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
                        ambientColor = Color.Black.copy(alpha = 0.20f),
                        spotColor = Color.Black.copy(alpha = 0.20f),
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
                text = "Settings",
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
            // 1. YouTube Account Card with 3D Water Droplet "Sign in" Pill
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
                                runCatching { Account.signOut() }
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
                            .background(c.onSurface.copy(alpha = 0.10f)),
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
                                ambientColor = Color(0xFFFF3B5C).copy(alpha = 0.26f),
                                spotColor = Color(0xFFFF3B5C).copy(alpha = 0.26f),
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
                            text = if (profile == null) "Sign in" else "Sign out",
                            color = if (profile == null) Color(0xFFE01E46) else c.onSurface,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                        )
                    }
                }
            }

            // 2. Customization — Inline Expandable Card with 3D Water Droplet Pills
            item(key = "customization_section") {
                Text(
                    text = "Customization",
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
                                .background(c.onSurface.copy(alpha = 0.08f)),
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
                                "Appearance & Theme",
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                color = c.onSurface,
                            )
                            Text(
                                "Theme mode, color palette and UI style",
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
                            "system" to "System",
                            "light" to "Light",
                            "dark" to "Dark",
                            "amoled" to "AMOLED",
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
                                    "dark" -> Color(0xFF495466)
                                    "amoled" -> Color(0xFFE58FB4)
                                    else -> null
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
                                            accent = pillAccent,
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
                                        color = if (id == "dark" && !isLight) Color.White else Color(0xFF12151C),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 3. Display & Smoothness — Inline Expandable Refresh Rate Card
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
                                .background(c.onSurface.copy(alpha = 0.08f)),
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
                                            accent = pillAccent,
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
                                        color = Color(0xFF12151C),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 4. Player & Interface — General Modification
            item(key = "general_mod_section") {
                Text(
                    text = "Player & Interface",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = c.onSurface,
                    modifier = Modifier.padding(top = 4.dp, bottom = 2.dp),
                )
                SettingsAuroraRow(
                    icon = Icons.Rounded.Tune,
                    title = "General Modification",
                    subtitle = "Font, gestures, quality & downloads",
                    trailingIcon = Icons.Rounded.ExpandMore,
                    onClick = {
                        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                        runCatching {
                            context.startActivity(Intent(context, Class.forName("com.tensei.ytxtube.GeneralModActivity")))
                        }.onFailure {
                            android.widget.Toast.makeText(context, "All modifications are active", android.widget.Toast.LENGTH_SHORT).show()
                        }
                    },
                )
            }

            // 5. Language — Expandable Pill Row
            item(key = "language_section") {
                Text(
                    text = "Language",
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
                                .background(c.onSurface.copy(alpha = 0.08f)),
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
                                "Language",
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                color = c.onSurface,
                            )
                            Text(
                                if (langCode == "hi") "हिन्दी (Hindi)" else if (langCode == "en") "English" else "Auto (System)",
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
                                        color = Color(0xFF12151C),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 6. Data & Storage — Expandable Storage & Cache Cleaner
            item(key = "storage_section") {
                Text(
                    text = "Data & Storage",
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
                                .background(c.onSurface.copy(alpha = 0.08f)),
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
                                "Storage Usage",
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
                                    color = Color(0xFF12151C),
                                )
                            }
                        }
                    }
                }
            }

            // 7. About — Version, Check for updates, Developer
            item(key = "about_section") {
                Text(
                    text = "About",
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
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Info, null, tint = c.onSurface, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Version", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = c.onSurface)
                            Text("SSYouTube $versionName", fontSize = 12.sp, color = c.onSurfaceVariant)
                        }
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(Color(0xFF134E2A))
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                        ) {
                            Text("• Up to date", color = Color(0xFF8CF2B0), fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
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
                            Text("Check for updates", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = c.onSurface)
                            Text("New GitHub releases install from inside the app", fontSize = 12.sp, color = c.onSurfaceVariant)
                        }
                        Icon(Icons.Rounded.ExpandMore, null, tint = c.onSurfaceVariant, modifier = Modifier.size(20.dp))
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Code, null, tint = c.onSurface, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Developer", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = c.onSurface)
                            Text("Sunil Sonu · SS", fontSize = 12.sp, color = c.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsAuroraRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    trailingIcon: ImageVector,
    onClick: () -> Unit,
) {
    val c = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .pastelAuroraCard()
            .clickable(interactionSource = null, indication = null, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(c.onSurface.copy(alpha = 0.08f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = c.onSurface, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = c.onSurface)
            Text(
                subtitle,
                fontSize = 12.5.sp,
                color = c.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(trailingIcon, contentDescription = null, tint = c.onSurface, modifier = Modifier.size(22.dp))
    }
}
