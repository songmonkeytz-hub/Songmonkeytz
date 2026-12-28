package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.CoverTheme
import com.example.ui.theme.OnAirVermilion
import com.example.ui.theme.SignalMint
import com.example.ui.theme.VuAmber
import kotlin.math.sin

fun formatMillis(ms: Long): String {
    if (ms <= 0L) return "0:00"
    val totalSec = ms / 1000L
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    return "$mins:${secs.toString().padStart(2, '0')}"
}

@Composable
fun StudioAsyncImage(
    resId: Int,
    contentDescription: String,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop
) {
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(resId)
    } else {
        null
    }
    AsyncImage(
        model = resId,
        contentDescription = contentDescription,
        placeholder = previewPainter,
        error = previewPainter,
        modifier = modifier,
        contentScale = contentScale
    )
}

@Composable
fun CoverArtwork(
    theme: CoverTheme,
    size: Dp,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 14.dp
) {
    val shape = RoundedCornerShape(cornerRadius)
    val resId = when (theme) {
        CoverTheme.AMBER -> R.drawable.img_songmonkeytz_cover
        CoverTheme.MIDNIGHT -> R.drawable.img_songmonkeytz_cover
        CoverTheme.NEON -> R.drawable.img_songmonkeytz_cover
        CoverTheme.SLATE -> R.drawable.img_songmonkeytz_cover
    }
    val overlayBrush = when (theme) {
        CoverTheme.AMBER -> Brush.linearGradient(
            listOf(VuAmber.copy(alpha = 0.16f), Color.Transparent)
        )
        CoverTheme.MIDNIGHT -> Brush.linearGradient(
            listOf(Color(0xFF09090D).copy(alpha = 0.35f), OnAirVermilion.copy(alpha = 0.22f))
        )
        CoverTheme.NEON -> Brush.linearGradient(
            listOf(OnAirVermilion.copy(alpha = 0.28f), Color.Transparent)
        )
        CoverTheme.SLATE -> Brush.linearGradient(
            listOf(Color(0xFF1F212B).copy(alpha = 0.42f), Color(0xFF09090D).copy(alpha = 0.50f))
        )
    }

    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
    ) {
        StudioAsyncImage(
            resId = resId,
            contentDescription = stringResource(R.string.cd_album_cover),
            modifier = Modifier.fillMaxSize()
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(overlayBrush)
        )
    }
}

@Composable
fun OnAirBadge(
    isOnAir: Boolean,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    val transition = rememberInfiniteTransition(label = "on_air_pulse")
    val pulse by transition.animateFloat(
        initialValue = 0.45f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_alpha"
    )
    val dotColor = if (isOnAir) OnAirVermilion.copy(alpha = pulse) else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
    val bgColor = if (isOnAir) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh
    val textColor = if (isOnAir) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
    val borderColor = if (isOnAir) OnAirVermilion.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outlineVariant

    val baseMod = if (onClick != null) {
        modifier
            .clip(CircleShape)
            .clickable(onClick = onClick)
    } else {
        modifier
    }

    Box(
        modifier = baseMod
            .height(34.dp)
            .background(bgColor, CircleShape)
            .border(1.dp, borderColor, CircleShape)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .background(dotColor, CircleShape)
            )
            Text(
                text = if (isOnAir) stringResource(R.string.status_on_air) else stringResource(R.string.status_off_air),
                style = MaterialTheme.typography.labelSmall,
                color = textColor
            )
        }
    }
}

@Composable
fun ListenerCountPill(
    count: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val label = if (count == 1) "1 LISTENING" else "$count LISTENING"
    val borderColor = if (count > 0) VuAmber.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outlineVariant
    val bgColor = if (count > 0) MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f) else MaterialTheme.colorScheme.surfaceContainerHigh
    val tintColor = if (count > 0) VuAmber else MaterialTheme.colorScheme.onSurfaceVariant

    Surface(
        onClick = onClick,
        color = bgColor,
        shape = CircleShape,
        modifier = modifier
            .height(34.dp)
            .border(1.dp, borderColor, CircleShape)
            .testTag("listener_count_pill")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Headphones,
                contentDescription = stringResource(R.string.cd_live_listeners),
                tint = tintColor,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = tintColor,
                maxLines = 1
            )
        }
    }
}

@Composable
fun VuMeterBars(
    active: Boolean,
    barCount: Int = 20,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "vu_meter")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (Math.PI * 2).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(1600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "vu_phase"
    )
    val primary = OnAirVermilion
    val secondary = VuAmber
    val tertiary = SignalMint
    val idleColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)

    Canvas(modifier = modifier) {
        val gap = 4.dp.toPx()
        val totalGap = gap * (barCount - 1)
        val barWidth = ((size.width - totalGap) / barCount).coerceAtLeast(2f)
        val maxHeight = size.height

        for (i in 0 until barCount) {
            val normalized = if (active) {
                val w1 = sin(phase + i * 0.55f)
                val w2 = sin(phase * 1.7f - i * 0.35f)
                val raw = ((w1 * 0.55f + w2 * 0.45f) + 1f) * 0.5f
                0.18f + raw * 0.78f
            } else {
                0.12f
            }
            val barH = maxHeight * normalized
            val x = i * (barWidth + gap)
            val y = (maxHeight - barH) / 2f
            val color = when {
                !active -> idleColor
                i > barCount * 0.75f -> primary
                i > barCount * 0.42f -> tertiary
                else -> secondary
            }
            drawRoundRect(
                color = color,
                topLeft = Offset(x, y),
                size = Size(barWidth, barH),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
            )
        }
    }
}

@Composable
fun StatusPill(
    label: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = containerColor,
        contentColor = contentColor,
        shape = RoundedCornerShape(8.dp),
        modifier = modifier
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun EmptyStudioCard(
    title: String,
    subtitle: String,
    primaryLabel: String,
    primaryIcon: ImageVector,
    onPrimaryClick: () -> Unit,
    modifier: Modifier = Modifier,
    secondaryLabel: String? = null,
    onSecondaryClick: (() -> Unit)? = null,
    showArtwork: Boolean = true
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = MaterialTheme.shapes.large,
        tonalElevation = 1.dp
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (showArtwork) {
                StudioAsyncImage(
                    resId = R.drawable.img_songmonkeytz_cover,
                    contentDescription = stringResource(R.string.cd_empty_booth),
                    modifier = Modifier
                        .size(200.dp)
                        .clip(MaterialTheme.shapes.large)
                        .border(1.5.dp, OnAirVermilion.copy(alpha = 0.55f), MaterialTheme.shapes.large)
                )
                Spacer(modifier = Modifier.height(18.dp))
            }
            Text(
                text = title,
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(20.dp))
            Button(
                onClick = onPrimaryClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("empty_primary_cta"),
                shape = MaterialTheme.shapes.large,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
            ) {
                Icon(primaryIcon, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(primaryLabel, style = MaterialTheme.typography.labelLarge)
            }
            if (secondaryLabel != null && onSecondaryClick != null) {
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    onClick = onSecondaryClick,
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("empty_secondary_cta")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = secondaryLabel,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
    }
}
