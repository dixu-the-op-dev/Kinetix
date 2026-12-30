package com.kinetix.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.PanTool
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kinetix.app.ui.theme.LocalKinetixPalette
import kotlin.math.sin

/**
 * Clean obsidian iOS Liquid Glass container with top specular sheen & 0.75dp hairline rim.
 */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 22.dp,
    borderColor: Color? = null,
    backgroundColor: Color? = null,
    content: @Composable () -> Unit
) {
    val palette = LocalKinetixPalette.current
    val shape = RoundedCornerShape(cornerRadius)
    val baseFill = backgroundColor ?: palette.surface
    Box(
        modifier = modifier
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        baseFill.copy(alpha = 0.96f),
                        baseFill.copy(alpha = 0.88f)
                    )
                )
            )
            .border(
                width = 0.75.dp,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        borderColor ?: Color(0x2FFFFFFF),
                        borderColor?.copy(alpha = 0.5f) ?: Color(0x0DFFFFFF)
                    )
                ),
                shape = shape
            )
    ) {
        content()
    }
}

/**
 * iOS-style subtle uppercase inset section header.
 */
@Composable
fun IosSectionHeader(
    title: String,
    modifier: Modifier = Modifier
) {
    val palette = LocalKinetixPalette.current
    Text(
        text = title.uppercase(),
        color = palette.textMuted,
        style = androidx.compose.material3.MaterialTheme.typography.labelMedium,
        modifier = modifier.padding(start = 14.dp, bottom = 6.dp)
    )
}

/**
 * Audio-RMS reactive cyan waveform bar visualizer.
 */
@Composable
fun VoiceWaveform(
    active: Boolean,
    audioRms: Float,
    barCount: Int = 25,
    modifier: Modifier = Modifier
        .fillMaxWidth()
        .height(34.dp)
) {
    val palette = LocalKinetixPalette.current
    val transition = rememberInfiniteTransition(label = "waveform")
    val wavePhase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (Math.PI * 2.0).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(1100, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "wave_phase"
    )

    Canvas(modifier = modifier) {
        val barWidth = 3.dp.toPx()
        val gap = (size.width - barCount * barWidth) / (barCount - 1).coerceAtLeast(1)
        val center = (barCount - 1) / 2f
        val maxH = size.height
        val amp = if (active) (0.35f + audioRms.coerceIn(0f, 1f) * 0.65f) else 0.14f

        for (i in 0 until barCount) {
            val dist = kotlin.math.abs(i - center) / center.coerceAtLeast(1f)
            val envelope = (1f - dist * 0.85f).coerceAtLeast(0.15f)
            val osc = if (active) {
                (sin(wavePhase + i * 0.65f) * 0.5f + 0.5f)
            } else {
                0.28f
            }
            val barH = (maxH * envelope * (0.18f + 0.82f * osc) * amp).coerceIn(3.dp.toPx(), maxH)
            val x = i * (barWidth + gap)
            val y = (maxH - barH) / 2f
            val color = if (active) {
                if (dist < 0.35f) palette.cyanPrimary else palette.cyanBright.copy(alpha = 0.72f)
            } else {
                palette.textMuted.copy(alpha = 0.4f)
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

/**
 * Animated checkmark badge for Agent timeline & History steps.
 */
@Composable
fun AnimatedStepCheck(
    completed: Boolean,
    failed: Boolean = false,
    size: Dp = 18.dp
) {
    val palette = LocalKinetixPalette.current
    val scale by animateFloatAsState(
        targetValue = if (completed || failed) 1f else 0.85f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "step_check_scale"
    )
    val bg by animateColorAsState(
        targetValue = when {
            failed -> palette.danger.copy(alpha = 0.2f)
            completed -> palette.success.copy(alpha = 0.2f)
            else -> palette.pillInactive
        },
        label = "step_check_bg"
    )
    val tint = when {
        failed -> palette.danger
        completed -> palette.success
        else -> palette.textMuted
    }
    Box(
        modifier = Modifier
            .size(size)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .background(bg)
            .border(1.dp, tint.copy(alpha = 0.45f), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        if (completed || failed) {
            Icon(
                imageVector = if (failed) Icons.Rounded.Close else Icons.Rounded.Check,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(size * 0.65f)
            )
        }
    }
}

enum class KinetixTab(val route: String, val label: String, val icon: ImageVector) {
    AGENT("agent", "Agent", Icons.Rounded.Home),
    GESTURES("gestures", "Gestures", Icons.Rounded.PanTool),
    HISTORY("history", "History", Icons.Rounded.History),
    SETTINGS("settings", "Settings", Icons.Rounded.Settings)
}

/**
 * Floating iOS-27 liquid glass bottom pill navigation bar with spring sliding selection indicator.
 */
@Composable
fun FloatingPillNavBar(
    selectedTab: KinetixTab,
    onSelect: (KinetixTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalKinetixPalette.current
    val tabs = KinetixTab.entries
    val selectedIndex = tabs.indexOf(selectedTab).coerceAtLeast(0)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(60.dp)
                .clip(RoundedCornerShape(30.dp))
                .background(
                    Brush.verticalGradient(
                        listOf(palette.surfaceElevated.copy(alpha = 0.96f), palette.surface.copy(alpha = 0.96f))
                    )
                )
                .border(1.dp, palette.hairlineRim, RoundedCornerShape(30.dp))
                .padding(6.dp)
        ) {
            val slotWidth = maxWidth / tabs.size
            val indicatorOffset by animateDpAsState(
                targetValue = slotWidth * selectedIndex,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMediumLow
                ),
                label = "nav_indicator"
            )

            // Sliding glass selection pill
            Box(
                modifier = Modifier
                    .offset(x = indicatorOffset)
                    .width(slotWidth)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(24.dp))
                    .background(palette.cyanDeep.copy(alpha = 0.34f))
                    .border(1.dp, palette.cyanPrimary.copy(alpha = 0.42f), RoundedCornerShape(24.dp))
            )

            Row(modifier = Modifier.fillMaxWidth().fillMaxHeight()) {
                tabs.forEach { tab ->
                    val isSelected = tab == selectedTab
                    val tint by animateColorAsState(
                        targetValue = if (isSelected) palette.cyanPrimary else palette.textSecondary,
                        label = "tab_tint"
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(24.dp))
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) { onSelect(tab) },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = tab.icon,
                            contentDescription = tab.label,
                            tint = tint,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun StatusPill(
    label: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = color.copy(alpha = 0.16f),
        shape = RoundedCornerShape(50),
        border = androidx.compose.foundation.BorderStroke(1.dp, color.copy(alpha = 0.42f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(color)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                color = color,
                style = androidx.compose.material3.MaterialTheme.typography.labelMedium
            )
        }
    }
}
