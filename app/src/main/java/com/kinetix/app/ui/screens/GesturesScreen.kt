package com.kinetix.app.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PanTool
import androidx.compose.material.icons.rounded.SwipeVertical
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.kinetix.app.agent.AgentRuntimeState
import com.kinetix.app.data.prefs.KinetixSettings
import com.kinetix.app.gesture.GestureClassifier
import com.kinetix.app.ui.components.GlassCard
import com.kinetix.app.ui.components.StatusPill
import com.kinetix.app.ui.theme.LocalKinetixPalette

@Composable
fun GesturesScreen(
    settings: KinetixSettings,
    onUpdateSettings: ((KinetixSettings) -> KinetixSettings) -> Unit,
    onToggleMiniTab: (Boolean) -> Unit
) {
    val palette = LocalKinetixPalette.current
    val landmarks by AgentRuntimeState.handLandmarks.collectAsState()
    val activeGesture by AgentRuntimeState.activeGesture.collectAsState()
    val isPinching by AgentRuntimeState.isPinching.collectAsState()
    val isRunning by AgentRuntimeState.isGestureRunning.collectAsState()
    val modelError by AgentRuntimeState.modelErrorBanner.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = 104.dp)
    ) {
        if (!modelError.isNullOrBlank()) {
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp),
                cornerRadius = 16.dp,
                borderColor = palette.amber.copy(alpha = 0.5f)
            ) {
                Text(
                    text = "⚠ $modelError",
                    color = palette.amber,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }

        // Live 21-point Hand Exoskeleton Preview Card
        GlassCard(
            modifier = Modifier
                .fillMaxWidth()
                .height(250.dp),
            cornerRadius = 24.dp,
            borderColor = if (isRunning) palette.cyanPrimary.copy(alpha = 0.4f) else palette.hairlineRim
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFF0A1017))
            ) {
                Canvas(modifier = Modifier.fillMaxSize().padding(16.dp)) {
                    val w = size.width
                    val h = size.height
                    if (landmarks.size >= 21) {
                        for ((a, b) in GestureClassifier.HAND_CONNECTIONS) {
                            val pa = landmarks[a]
                            val pb = landmarks[b]
                            val start = Offset((1f - pa.x) * w, pa.y * h)
                            val end = Offset((1f - pb.x) * w, pb.y * h)
                            drawLine(
                                color = palette.cyanPrimary.copy(alpha = 0.72f),
                                start = start,
                                end = end,
                                strokeWidth = 5f,
                                cap = StrokeCap.Round
                            )
                            drawLine(
                                color = Color.White.copy(alpha = 0.9f),
                                start = start,
                                end = end,
                                strokeWidth = 2f,
                                cap = StrokeCap.Round
                            )
                        }
                        landmarks.forEachIndexed { idx, p ->
                            val center = Offset((1f - p.x) * w, p.y * h)
                            val isTip = idx == 4 || idx == 8 || idx == 12 || idx == 16 || idx == 20
                            drawCircle(
                                color = palette.cyanPrimary.copy(alpha = 0.35f),
                                radius = if (isTip) 14f else 9f,
                                center = center
                            )
                            drawCircle(
                                color = Color.White,
                                radius = if (isTip) 6f else 4f,
                                center = center
                            )
                        }
                        if (isPinching) {
                            val cx = ((1f - landmarks[4].x) + (1f - landmarks[8].x)) * 0.5f * w
                            val cy = (landmarks[4].y + landmarks[8].y) * 0.5f * h
                            drawCircle(
                                color = palette.cyanPrimary,
                                radius = 26f,
                                center = Offset(cx, cy),
                                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 4f)
                            )
                        }
                    } else {
                        // Subtle idle guide silhouette dots
                        val cx = w / 2f
                        val cy = h / 2f
                        drawCircle(
                            color = palette.cyanDeep.copy(alpha = 0.25f),
                            radius = 52f,
                            center = Offset(cx, cy)
                        )
                    }
                }

                // Top floating status pill
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 12.dp)
                ) {
                    val label = when {
                        !isRunning -> "Mini-Tab Off • Ready"
                        activeGesture.badge.isNotEmpty() -> "${activeGesture.badge} • Active"
                        else -> "Tracking Hand…"
                    }
                    StatusPill(
                        label = label,
                        color = if (isRunning) palette.success else palette.textSecondary
                    )
                }

                if (landmarks.isEmpty()) {
                    Text(
                        text = if (isRunning) "Show your hand to the camera" else "Launch the floating mini-tab to start 21-pt tracking",
                        color = palette.textMuted,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 14.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // One-tap Launch Floating Gesture Mini-Tab button
        Button(
            onClick = { onToggleMiniTab(!isRunning) },
            colors = ButtonDefaults.buttonColors(
                containerColor = if (isRunning) palette.danger.copy(alpha = 0.2f) else palette.cyanPrimary,
                contentColor = if (isRunning) palette.danger else palette.background
            ),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .then(
                    if (isRunning) Modifier.border(1.dp, palette.danger.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                    else Modifier
                )
        ) {
            Text(
                text = if (isRunning) "Stop Floating Gesture Mini-Tab" else "Launch Floating Gesture Mini-Tab",
                style = MaterialTheme.typography.titleSmall
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Grouped Inset Gesture Toggles
        GlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 20.dp) {
            Column(modifier = Modifier.padding(vertical = 4.dp)) {
                GestureToggleRow(
                    icon = Icons.Rounded.TouchApp,
                    title = "Pinch (4, 8)",
                    subtitle = "→ Tap at cursor",
                    checked = settings.pinchTapEnabled,
                    onCheckedChange = { v -> onUpdateSettings { it.copy(pinchTapEnabled = v) } }
                )
                HorizontalDivider(color = palette.hairlineRim, modifier = Modifier.padding(horizontal = 16.dp))
                GestureToggleRow(
                    icon = Icons.Rounded.TouchApp,
                    title = "Pinch Hold (600ms)",
                    subtitle = "→ Long press",
                    checked = settings.pinchHoldEnabled,
                    onCheckedChange = { v -> onUpdateSettings { it.copy(pinchHoldEnabled = v) } }
                )
                HorizontalDivider(color = palette.hairlineRim, modifier = Modifier.padding(horizontal = 16.dp))
                GestureToggleRow(
                    icon = Icons.Rounded.SwipeVertical,
                    title = "2-Finger Up / Down",
                    subtitle = "→ Scroll page",
                    checked = settings.twoFingerScrollEnabled,
                    onCheckedChange = { v -> onUpdateSettings { it.copy(twoFingerScrollEnabled = v) } }
                )
                HorizontalDivider(color = palette.hairlineRim, modifier = Modifier.padding(horizontal = 16.dp))
                GestureToggleRow(
                    icon = Icons.Rounded.PanTool,
                    title = "Open Palm Hold (700ms)",
                    subtitle = "→ Press Back",
                    checked = settings.openPalmBackEnabled,
                    onCheckedChange = { v -> onUpdateSettings { it.copy(openPalmBackEnabled = v) } }
                )
                HorizontalDivider(color = palette.hairlineRim, modifier = Modifier.padding(horizontal = 16.dp))
                GestureToggleRow(
                    icon = Icons.Rounded.PanTool,
                    title = "Closed Fist",
                    subtitle = "→ Play / Pause media",
                    checked = settings.fistPlayPauseEnabled,
                    onCheckedChange = { v -> onUpdateSettings { it.copy(fistPlayPauseEnabled = v) } }
                )
                HorizontalDivider(color = palette.hairlineRim, modifier = Modifier.padding(horizontal = 16.dp))
                GestureToggleRow(
                    icon = Icons.Rounded.TouchApp,
                    title = "Index Move",
                    subtitle = "→ EMA floating cursor dot",
                    checked = settings.indexCursorEnabled,
                    onCheckedChange = { v -> onUpdateSettings { it.copy(indexCursorEnabled = v) } }
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Calibration Sliders
        GlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 20.dp) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Pinch Threshold", color = palette.textPrimary, style = MaterialTheme.typography.titleSmall)
                    Text(
                        String.format("%.3f", settings.pinchThreshold),
                        color = palette.cyanPrimary,
                        style = MaterialTheme.typography.labelMedium
                    )
                }
                Slider(
                    value = settings.pinchThreshold,
                    onValueChange = { v -> onUpdateSettings { it.copy(pinchThreshold = v) } },
                    valueRange = 0.03f..0.11f,
                    colors = SliderDefaults.colors(
                        thumbColor = palette.cyanPrimary,
                        activeTrackColor = palette.cyanPrimary
                    )
                )

                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Scroll Sensitivity", color = palette.textPrimary, style = MaterialTheme.typography.titleSmall)
                    Text(
                        String.format("%.1fx", settings.scrollSensitivity),
                        color = palette.cyanPrimary,
                        style = MaterialTheme.typography.labelMedium
                    )
                }
                Slider(
                    value = settings.scrollSensitivity,
                    onValueChange = { v -> onUpdateSettings { it.copy(scrollSensitivity = v) } },
                    valueRange = 0.4f..2.0f,
                    colors = SliderDefaults.colors(
                        thumbColor = palette.cyanPrimary,
                        activeTrackColor = palette.cyanPrimary
                    )
                )
            }
        }
    }
}

@Composable
private fun GestureToggleRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val palette = LocalKinetixPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = palette.cyanBright,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = palette.textPrimary, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, color = palette.textSecondary, style = MaterialTheme.typography.bodySmall)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = Color(0xFF30D158),
                uncheckedThumbColor = Color.White,
                uncheckedTrackColor = Color(0xFF39393D),
                uncheckedBorderColor = Color.Transparent
            )
        )
    }
}
