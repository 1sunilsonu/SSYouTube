package com.tensei.ytxtube

import android.content.Context
import android.view.HapticFeedbackConstants
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private fun Modifier.liquidDropletPill(
    isLight: Boolean,
    selected: Boolean,
): Modifier = drawWithCache {
    val radius = size.height / 2f
    val corner = CornerRadius(radius, radius)
    val minDim = size.minDimension.coerceAtLeast(1f)
    val accent = Color(0xFF39C2F0)

    val fill = when {
        selected && isLight -> Brush.verticalGradient(
            0.0f to accent.copy(alpha = 0.44f),
            0.50f to Color.White.copy(alpha = 0.90f),
            1.0f to accent.copy(alpha = 0.36f),
        )
        selected -> Brush.verticalGradient(
            0.0f to accent.copy(alpha = 0.58f),
            0.50f to Color(0xFF1D283A).copy(alpha = 0.88f),
            1.0f to accent.copy(alpha = 0.46f),
        )
        isLight -> Brush.verticalGradient(
            0.0f to Color.White.copy(alpha = 0.94f),
            0.48f to Color(0xFFF0F5FC).copy(alpha = 0.78f),
            1.0f to Color.White.copy(alpha = 0.90f),
        )
        else -> Brush.verticalGradient(
            0.0f to Color(0xFF34425C).copy(alpha = 0.70f),
            0.50f to Color(0xFF1B2232).copy(alpha = 0.86f),
            1.0f to Color(0xFF2D3A52).copy(alpha = 0.78f),
        )
    }

    val specular = Brush.radialGradient(
        colors = listOf(
            Color.White.copy(alpha = if (isLight) 0.96f else if (selected) 0.56f else 0.38f),
            Color.Transparent,
        ),
        center = Offset(size.width * 0.32f, size.height * 0.22f),
        radius = minDim * 0.54f,
    )

    val rim = Brush.verticalGradient(
        0.0f to Color.White.copy(alpha = if (isLight) 0.98f else if (selected) 0.78f else 0.52f),
        1.0f to Color.White.copy(alpha = if (isLight) 0.90f else if (selected) 0.62f else 0.38f),
    )

    val strokePx = if (selected) 1.55.dp.toPx() else 1.2.dp.toPx()
    val insetPx = 3.dp.toPx()

    onDrawBehind {
        drawRoundRect(brush = fill, cornerRadius = corner)
        drawRoundRect(brush = specular, cornerRadius = corner)
        drawRoundRect(brush = rim, cornerRadius = corner, style = Stroke(width = strokePx))
        drawArc(
            color = Color.White.copy(alpha = if (isLight) 0.92f else if (selected) 0.76f else 0.54f),
            startAngle = 195f,
            sweepAngle = 105f,
            useCenter = false,
            topLeft = Offset(insetPx, insetPx),
            size = Size((size.width - insetPx * 2f).coerceAtLeast(4f), (size.height - insetPx * 2f).coerceAtLeast(4f)),
            style = Stroke(width = 1.7.dp.toPx(), cap = StrokeCap.Round),
        )
    }
}

@Composable
fun VideoAndShortsQualitySection(isLight: Boolean) {
    val context = LocalContext.current
    val view = LocalView.current
    val c = MaterialTheme.colorScheme
    val isAmoled = ThemeSettings.mode == "amoled"

    val prefs = remember {
        context.getSharedPreferences("ssyoutube_quality_prefs", Context.MODE_PRIVATE)
    }
    var videoHeight by remember {
        mutableIntStateOf(prefs.getInt("default_video_height", 0))
    }
    var shortsHeight by remember {
        mutableIntStateOf(prefs.getInt("default_shorts_height", 1080))
    }

    LaunchedEffect(videoHeight, shortsHeight) {
        runCatching {
            if (videoHeight == 0) {
                QualityPreference.updateVideoQualityMode(PlaybackQualityMode.AUTO)
            } else {
                QualityPreference.setSpecificVideoQuality(videoHeight)
            }
            if (shortsHeight == 0) {
                QualityPreference.updateShortsQualityMode(PlaybackQualityMode.AUTO)
            } else {
                QualityPreference.setSpecificShortsQuality(shortsHeight)
            }
        }
    }

    val cardShape = RoundedCornerShape(22.dp)
    val cardFill = when {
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
    val cardBorder = if (isLight) {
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

    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = "Video & Shorts Quality",
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            color = c.onSurface,
            modifier = Modifier.padding(top = 4.dp, bottom = 6.dp),
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(
                    elevation = if (isLight) 4.dp else 7.dp,
                    shape = cardShape,
                )
                .clip(cardShape)
                .background(cardFill)
                .border(1.15.dp, cardBorder, cardShape)
                .padding(horizontal = 14.dp, vertical = 13.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            QualitySelectorBlock(
                title = "Default Video Quality",
                selectedHeight = videoHeight,
                options = listOf(
                    0 to "Auto",
                    360 to "360p",
                    480 to "480p",
                    720 to "720p",
                    1080 to "1080p",
                    1440 to "1440p",
                    2160 to "2160p",
                ),
                isLight = isLight,
                onPick = { chosen ->
                    view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    videoHeight = chosen
                    prefs.edit().putInt("default_video_height", chosen).apply()
                },
            )

            QualitySelectorBlock(
                title = "Default Shorts Quality",
                selectedHeight = shortsHeight,
                options = listOf(
                    0 to "Auto",
                    480 to "480p",
                    720 to "720p",
                    1080 to "1080p",
                ),
                isLight = isLight,
                onPick = { chosen ->
                    view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    shortsHeight = chosen
                    prefs.edit().putInt("default_shorts_height", chosen).apply()
                },
            )
        }
    }
}

@Composable
private fun QualitySelectorBlock(
    title: String,
    selectedHeight: Int,
    options: List<Pair<Int, String>>,
    isLight: Boolean,
    onPick: (Int) -> Unit,
) {
    val c = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (isLight) Color.Black.copy(alpha = 0.045f) else Color.White.copy(alpha = 0.07f))
            .padding(horizontal = 10.dp, vertical = 9.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = c.onSurface,
            )
            Text(
                text = if (selectedHeight == 0) "Auto" else "${selectedHeight}p",
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = if (isLight) Color(0xFF1E9ED8) else Color(0xFF56CCF2),
            )
        }
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            options.forEach { (height, label) ->
                val isSelected = selectedHeight == height
                Box(
                    modifier = Modifier
                        .height(32.dp)
                        .shadow(if (isSelected) 4.dp else 1.dp, CircleShape)
                        .clip(CircleShape)
                        .liquidDropletPill(isLight = isLight, selected = isSelected)
                        .clickable(interactionSource = null, indication = null) { onPick(height) }
                        .padding(horizontal = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        fontSize = 11.5.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                        color = when {
                            isLight -> Color(0xFF12151C)
                            isSelected -> Color.White
                            else -> Color(0xFFE4ECF7)
                        },
                    )
                }
            }
        }
    }
}
