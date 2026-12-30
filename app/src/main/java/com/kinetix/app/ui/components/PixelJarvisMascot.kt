package com.kinetix.app.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

enum class JarvisState {
    IDLE,
    LISTENING,
    THINKING,
    EXECUTING,
    SUCCESS,
    ERROR
}

/**
 * Crisp 24x24 pixel-art Jarvis cyan-blue character drawn purely on Compose Canvas.
 * Zero GIF/video assets, GPU-composited, low-RAM friendly (~3 GB devices).
 */
@Composable
fun PixelJarvisMascot(
    state: JarvisState,
    audioRms: Float = 0f,
    size: Dp = 156.dp,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "jarvis_mascot")

    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "jarvis_phase"
    )

    val fastPulse by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 650, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "jarvis_pulse"
    )

    val sparklePhase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 450, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "jarvis_sparkle"
    )

    Canvas(modifier = modifier.size(size)) {
        val grid = 24f
        val px = minOf(this.size.width, this.size.height) / grid

        val isError = state == JarvisState.ERROR
        val coreGlow = when (state) {
            JarvisState.ERROR -> Color(0xFFFBBF24)
            JarvisState.SUCCESS -> Color(0xFF34D399)
            else -> Color(0xFF00E5FF)
        }
        val bodyLight = if (isError) Color(0xFFFDE68A) else Color(0xFFBAE6FD)
        val bodyMid = if (isError) Color(0xFFF59E0B) else Color(0xFF38BDF8)
        val bodyDark = if (isError) Color(0xFF92400E) else Color(0xFF0284C7)
        val bodyDeep = Color(0xFF0F2537)
        val visorBg = Color(0xFF07111B)
        val highlight = Color(0xFFE0F2FE)

        // Subtle bobbing or error micro-shake
        val bobY = when (state) {
            JarvisState.IDLE -> sin(phase * Math.PI * 2.0).toFloat() * 0.55f
            JarvisState.LISTENING -> sin(phase * Math.PI * 4.0).toFloat() * 0.35f
            JarvisState.THINKING -> 0f
            JarvisState.EXECUTING -> sin(phase * Math.PI * 6.0).toFloat() * 0.2f
            JarvisState.SUCCESS -> -abs(sin(sparklePhase * Math.PI)).toFloat() * 0.9f
            JarvisState.ERROR -> 0f
        }
        val shakeX = if (state == JarvisState.ERROR) {
            sin(sparklePhase * Math.PI * 6.0).toFloat() * 0.55f
        } else 0f

        // Halo glow behind robot (single radial gradient — zero blur shader overhead)
        val haloAlpha = when (state) {
            JarvisState.IDLE -> 0.24f
            JarvisState.LISTENING -> 0.32f + fastPulse * 0.16f + audioRms.coerceIn(0f, 1f) * 0.18f
            JarvisState.THINKING -> 0.30f + fastPulse * 0.12f
            JarvisState.EXECUTING -> 0.36f + fastPulse * 0.14f
            JarvisState.SUCCESS -> 0.42f
            JarvisState.ERROR -> 0.34f + fastPulse * 0.16f
        }
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    coreGlow.copy(alpha = haloAlpha),
                    bodyDark.copy(alpha = haloAlpha * 0.45f),
                    Color.Transparent
                ),
                center = Offset(this.size.width / 2f, this.size.height / 2f),
                radius = this.size.width * 0.55f
            ),
            radius = this.size.width * 0.55f
        )

        fun plot(x: Int, y: Int, color: Color) {
            drawRect(
                color = color,
                topLeft = Offset((x + shakeX) * px, (y + bobY) * px),
                size = Size(px + 0.5f, px + 0.5f)
            )
        }

        fun rect(x: Int, y: Int, w: Int, h: Int, color: Color) {
            for (dy in 0 until h) {
                for (dx in 0 until w) {
                    plot(x + dx, y + dy, color)
                }
            }
        }

        // --- ANTENNA ---
        val antennaBlink = when (state) {
            JarvisState.THINKING -> fastPulse > 0.45f
            JarvisState.LISTENING -> true
            JarvisState.ERROR -> fastPulse > 0.3f
            else -> phase < 0.7f
        }
        rect(11, 3, 2, 2, bodyDark)
        plot(11, 1, if (antennaBlink) coreGlow else bodyDark)
        plot(12, 1, if (antennaBlink) highlight else bodyMid)
        plot(11, 2, if (antennaBlink) bodyLight else bodyDark)
        plot(12, 2, if (antennaBlink) coreGlow else bodyDark)

        // --- EARS ---
        rect(3, 8, 2, 4, bodyDark)
        rect(3, 9, 1, 2, coreGlow.copy(alpha = 0.85f))
        rect(19, 8, 2, 4, bodyDark)
        rect(20, 9, 1, 2, coreGlow.copy(alpha = 0.85f))

        // --- HEAD SHELL (Rounded 24x24 pixel silhouette) ---
        rect(7, 5, 10, 1, bodyLight)      // top rim
        rect(6, 6, 12, 1, bodyMid)        // upper bevel
        rect(5, 7, 14, 6, bodyMid)        // main head
        rect(6, 13, 12, 1, bodyDark)      // chin bevel
        rect(8, 14, 8, 1, bodyDeep)       // neck shadow

        // Specular pixel bevels on head
        rect(7, 6, 4, 1, highlight)
        plot(6, 7, highlight)
        rect(17, 7, 1, 5, bodyDark)
        rect(5, 11, 1, 2, bodyDark)

        // --- VISOR SCREEN ---
        rect(7, 7, 10, 5, visorBg)
        plot(7, 7, bodyDeep)
        plot(16, 7, bodyDeep)
        plot(7, 11, bodyDeep)
        plot(16, 11, bodyDeep)

        // --- EXPRESSIVE EYES & MOUTH ---
        val isBlinking = state == JarvisState.IDLE && phase > 0.92f
        val scanOffset = if (state == JarvisState.THINKING) {
            ((sin(phase * Math.PI * 6.0) + 1.0) * 1.0).roundToInt().coerceIn(0, 2) - 1
        } else 0

        when {
            isBlinking -> {
                rect(8, 9, 3, 1, coreGlow)
                rect(13, 9, 3, 1, coreGlow)
            }
            state == JarvisState.LISTENING -> {
                // Alert wide cyan eyes
                rect(8, 8, 3, 2, coreGlow)
                rect(13, 8, 3, 2, coreGlow)
                plot(8, 8, highlight)
                plot(13, 8, highlight)
                // Audio-RMS reactive pixel mouth equalizer
                val amp = (audioRms.coerceIn(0.15f, 1f) * 3f).roundToInt().coerceIn(1, 3)
                rect(9, 11, 6, 1, bodyDark)
                for (mx in 9..14) {
                    val barH = if (mx == 11 || mx == 12) amp else (amp - 1).coerceAtLeast(1)
                    if (barH >= 2) plot(mx, 10, coreGlow) else plot(mx, 11, coreGlow)
                    plot(mx, 11, if ((mx + (fastPulse * 4).toInt()) % 2 == 0) highlight else coreGlow)
                }
            }
            state == JarvisState.THINKING -> {
                // Scanning eyes shifting left-right
                rect(9 + scanOffset, 8, 2, 2, coreGlow)
                rect(13 + scanOffset, 8, 2, 2, coreGlow)
                plot(9 + scanOffset, 8, highlight)
                plot(13 + scanOffset, 8, highlight)
                // Loading dots mouth
                val activeDot = (phase * 12f).toInt() % 3
                plot(10, 11, if (activeDot == 0) highlight else bodyDark)
                plot(12, 11, if (activeDot == 1) highlight else bodyDark)
                plot(14, 11, if (activeDot == 2) highlight else bodyDark)
            }
            state == JarvisState.EXECUTING -> {
                // Focused visor eyes
                rect(8, 8, 3, 2, coreGlow)
                rect(13, 8, 3, 2, coreGlow)
                rect(8, 8, 3, 1, highlight)
                rect(13, 8, 3, 1, highlight)
                // Determined straight visor line
                rect(10, 11, 4, 1, bodyBrightColor(coreGlow))
            }
            state == JarvisState.SUCCESS -> {
                // Happy curved pixel eyes + smile
                plot(8, 9, coreGlow); plot(9, 8, coreGlow); plot(10, 9, coreGlow)
                plot(13, 9, coreGlow); plot(14, 8, coreGlow); plot(15, 9, coreGlow)
                plot(10, 10, coreGlow); rect(11, 11, 2, 1, highlight); plot(13, 10, coreGlow)
            }
            state == JarvisState.ERROR -> {
                // Alert angled eyes + flat mouth
                plot(8, 8, coreGlow); plot(9, 9, coreGlow); plot(10, 8, coreGlow)
                plot(13, 8, coreGlow); plot(14, 9, coreGlow); plot(15, 8, coreGlow)
                rect(10, 11, 4, 1, coreGlow)
            }
            else -> {
                // IDLE glowing square eyes with sparkle
                rect(8, 8, 3, 2, coreGlow)
                rect(13, 8, 3, 2, coreGlow)
                plot(8, 8, highlight)
                plot(13, 8, highlight)
                rect(11, 11, 2, 1, bodyMid)
            }
        }

        // --- TORSO ---
        rect(7, 15, 10, 5, bodyMid)
        rect(8, 15, 8, 1, bodyLight)
        rect(7, 19, 10, 1, bodyDark)
        // Arms
        rect(5, 15, 2, 4, bodyDark)
        plot(5, 15, bodyMid)
        plot(5, 19, coreGlow.copy(alpha = 0.7f))
        rect(17, 15, 2, 4, bodyDark)
        plot(18, 15, bodyMid)
        plot(18, 19, coreGlow.copy(alpha = 0.7f))

        // Chest panel
        rect(9, 16, 6, 3, visorBg)
        if (state == JarvisState.EXECUTING) {
            // Animated chevron progress pixels
            val step = (phase * 12f).toInt() % 3
            plot(10 + step, 17, coreGlow)
            plot(11 + (step % 2), 17, highlight)
            plot(10, 16, bodyDark); plot(14, 18, bodyDark)
        } else {
            // Glowing chest core wave
            rect(10, 17, 4, 1, coreGlow)
            plot(11, 16, bodyMid.copy(alpha = 0.7f))
            plot(12, 18, bodyMid.copy(alpha = 0.7f))
        }

        // --- LEGS ---
        rect(8, 20, 3, 2, bodyDark)
        rect(13, 20, 3, 2, bodyDark)
        rect(8, 22, 3, 1, coreGlow.copy(alpha = 0.85f))
        rect(13, 22, 3, 1, coreGlow.copy(alpha = 0.85f))

        // --- CELEBRATORY SPARKLE BURST (SUCCESS) ---
        if (state == JarvisState.SUCCESS) {
            val s = sparklePhase
            val spColor = Color(0xFF6EE7B7).copy(alpha = (1f - s).coerceIn(0.2f, 1f))
            plot(2, (5 - s * 2).roundToInt(), spColor)
            plot(21, (4 - s * 2).roundToInt(), coreGlow.copy(alpha = spColor.alpha))
            plot(3, (14 + s * 2).roundToInt(), highlight.copy(alpha = spColor.alpha))
            plot(20, (14 + s * 2).roundToInt(), spColor)
        }

        // --- FLOATING PIXEL DUST (LISTENING) ---
        if (state == JarvisState.LISTENING) {
            val dustA = 0.45f + fastPulse * 0.4f
            plot(2, 7, coreGlow.copy(alpha = dustA))
            plot(21, 6, highlight.copy(alpha = dustA))
            plot(3, 17, bodyMid.copy(alpha = dustA))
            plot(20, 18, coreGlow.copy(alpha = dustA))
        }
    }
}

private fun bodyBrightColor(c: Color): Color = c.copy(alpha = 0.92f)
