package com.kinetix.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kinetix.app.agent.AgentRuntimeState
import com.kinetix.app.agent.StepStatus
import com.kinetix.app.data.prefs.KinetixSettings
import com.kinetix.app.ui.components.AnimatedStepCheck
import com.kinetix.app.ui.components.GlassCard
import com.kinetix.app.ui.components.JarvisState
import com.kinetix.app.ui.components.PixelJarvisMascot
import com.kinetix.app.ui.components.StatusPill
import com.kinetix.app.ui.components.VoiceWaveform
import com.kinetix.app.ui.theme.LocalKinetixPalette

@Composable
fun AgentScreen(
    settings: KinetixSettings,
    onSummonVoice: () -> Unit,
    onRunCommand: (String) -> Unit,
    onStopAgent: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit
) {
    val palette = LocalKinetixPalette.current
    val jarvisState by AgentRuntimeState.jarvisState.collectAsState()
    val statusLabel by AgentRuntimeState.statusLabel.collectAsState()
    val audioRms by AgentRuntimeState.audioRms.collectAsState()
    val transcript by AgentRuntimeState.liveTranscript.collectAsState()
    val steps by AgentRuntimeState.activeSteps.collectAsState()
    val accConnected by AgentRuntimeState.isAccessibilityConnected.collectAsState()

    var commandInput by remember { mutableStateOf("") }
    val isBusy = jarvisState == JarvisState.LISTENING ||
        jarvisState == JarvisState.THINKING ||
        jarvisState == JarvisState.EXECUTING

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = 104.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (!accConnected) {
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp)
                    .clickable { onOpenAccessibilitySettings() },
                cornerRadius = 16.dp,
                borderColor = palette.amber.copy(alpha = 0.45f)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StatusPill(label = "Action Needed", color = palette.amber)
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "Enable Accessibility Service to run UI actions",
                        color = palette.textPrimary,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Provider badge
        StatusPill(
            label = "${settings.provider.displayName} • ${settings.activeModel}",
            color = palette.cyanBright
        )

        Spacer(modifier = Modifier.height(12.dp))

        // Hero 24x24 Animated Pixel Jarvis Mascot
        Box(
            modifier = Modifier
                .clip(CircleShape)
                .clickable {
                    if (isBusy) onStopAgent() else onSummonVoice()
                }
                .padding(8.dp),
            contentAlignment = Alignment.Center
        ) {
            PixelJarvisMascot(
                state = jarvisState,
                audioRms = audioRms,
                size = 184.dp
            )
        }

        Text(
            text = statusLabel,
            color = when (jarvisState) {
                JarvisState.ERROR -> palette.amber
                JarvisState.SUCCESS -> palette.success
                else -> palette.cyanBright
            },
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center
        )

        if (transcript.isNotEmpty()) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "“$transcript”",
                color = palette.textSecondary,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Reactive audio waveform
        VoiceWaveform(
            active = jarvisState == JarvisState.LISTENING || jarvisState == JarvisState.THINKING,
            audioRms = audioRms,
            modifier = Modifier
                .fillMaxWidth(0.78f)
                .height(34.dp)
        )

        Spacer(modifier = Modifier.height(18.dp))

        // Primary Mic / Stop CTA + Quick Typed Command Bar
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            cornerRadius = 22.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = commandInput,
                    onValueChange = { commandInput = it },
                    placeholder = {
                        Text(
                            "Type or say a command…",
                            color = palette.textMuted,
                            style = MaterialTheme.typography.bodySmall
                        )
                    },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = androidx.compose.ui.graphics.Color.Transparent,
                        unfocusedBorderColor = androidx.compose.ui.graphics.Color.Transparent,
                        focusedTextColor = palette.textPrimary,
                        unfocusedTextColor = palette.textPrimary,
                        cursorColor = palette.cyanPrimary
                    ),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(
                        onSend = {
                            if (commandInput.isNotBlank()) {
                                onRunCommand(commandInput)
                                commandInput = ""
                            }
                        }
                    ),
                    modifier = Modifier.weight(1f)
                )

                if (commandInput.isNotBlank()) {
                    IconButton(
                        onClick = {
                            onRunCommand(commandInput)
                            commandInput = ""
                        },
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(palette.cyanPrimary)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Send,
                            contentDescription = "Send command",
                            tint = palette.background,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                } else {
                    IconButton(
                        onClick = { if (isBusy) onStopAgent() else onSummonVoice() },
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(if (isBusy) palette.danger else palette.cyanPrimary)
                    ) {
                        Icon(
                            imageVector = if (isBusy) Icons.Rounded.Stop else Icons.Rounded.Mic,
                            contentDescription = if (isBusy) "Stop" else "Speak",
                            tint = palette.background,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Active Step Plan Pill (mirrors reference horizontal step progression)
        AnimatedVisibility(
            visible = steps.isNotEmpty(),
            enter = fadeIn() + scaleIn(initialScale = 0.94f)
        ) {
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 18.dp,
                borderColor = palette.cyanPrimary.copy(alpha = 0.3f)
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        text = "Live Execution Plan",
                        color = palette.textSecondary,
                        style = MaterialTheme.typography.labelMedium
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        items(steps, key = { it.index }) { step ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(
                                    modifier = Modifier
                                        .width(108.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(palette.surfaceElevated)
                                        .border(
                                            1.dp,
                                            if (step.status == StepStatus.ACTIVE) palette.cyanPrimary.copy(alpha = 0.6f)
                                            else palette.hairlineRim,
                                            RoundedCornerShape(12.dp)
                                        )
                                        .padding(10.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    AnimatedStepCheck(
                                        completed = step.status == StepStatus.DONE,
                                        failed = step.status == StepStatus.FAILED
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = step.label,
                                        color = palette.textPrimary,
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Center
                                    )
                                }
                                if (step != steps.last()) {
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Icon(
                                        imageVector = Icons.Rounded.ArrowForward,
                                        contentDescription = null,
                                        tint = palette.cyanBright.copy(alpha = 0.6f),
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (steps.isEmpty()) {
            // Quick prompt chips
            val suggestions = listOf(
                "Open YouTube and search lo-fi music",
                "Open Settings and check Wi-Fi",
                "Scroll down and read screen",
                "Go to Home screen"
            )
            LazyRow(
                contentPadding = PaddingValues(vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(suggestions) { prompt ->
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(palette.surface)
                            .border(1.dp, palette.hairlineRim, RoundedCornerShape(50))
                            .clickable { onRunCommand(prompt) }
                            .padding(horizontal = 14.dp, vertical = 9.dp)
                    ) {
                        Text(
                            text = prompt,
                            color = palette.textSecondary,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }
    }
}
