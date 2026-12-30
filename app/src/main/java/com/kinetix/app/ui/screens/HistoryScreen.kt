package com.kinetix.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.kinetix.app.data.db.AgentRunWithSteps
import com.kinetix.app.ui.components.AnimatedStepCheck
import com.kinetix.app.ui.components.GlassCard
import com.kinetix.app.ui.components.StatusPill
import com.kinetix.app.ui.theme.LocalKinetixPalette
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HistoryScreen(
    runs: List<AgentRunWithSteps>,
    onRerunCommand: (String) -> Unit,
    onClearHistory: () -> Unit
) {
    val palette = LocalKinetixPalette.current
    var query by remember { mutableStateOf("") }
    var expandedId by remember { mutableStateOf<Long?>(null) }

    val filtered = remember(runs, query) {
        if (query.isBlank()) runs
        else runs.filter {
            it.run.command.contains(query, ignoreCase = true) ||
                it.run.appLabel.contains(query, ignoreCase = true) ||
                it.run.provider.contains(query, ignoreCase = true)
        }
    }

    val timeFormatter = remember { SimpleDateFormat("MMM d, h:mm a", Locale.getDefault()) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            GlassCard(
                modifier = Modifier.weight(1f),
                cornerRadius = 16.dp
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = {
                        Text("Search commands…", color = palette.textMuted, style = MaterialTheme.typography.bodySmall)
                    },
                    leadingIcon = {
                        Icon(Icons.Rounded.Search, contentDescription = null, tint = palette.textSecondary, modifier = Modifier.size(18.dp))
                    },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Color.Transparent,
                        unfocusedBorderColor = Color.Transparent,
                        focusedTextColor = palette.textPrimary,
                        unfocusedTextColor = palette.textPrimary,
                        cursorColor = palette.cyanPrimary
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            IconButton(
                onClick = onClearHistory,
                enabled = runs.isNotEmpty(),
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(palette.surface)
                    .border(1.dp, palette.hairlineRim, RoundedCornerShape(14.dp))
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = "Clear history",
                    tint = if (runs.isNotEmpty()) palette.textSecondary else palette.textMuted
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        if (filtered.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (runs.isEmpty()) "No automation runs yet.\nTry speaking or typing a command on the Agent tab."
                    else "No matching runs found.",
                    color = palette.textMuted,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(bottom = 104.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(filtered, key = { it.run.id }) { item ->
                    val run = item.run
                    val expanded = expandedId == run.id || expandedId == null && item == filtered.first()
                    val statusColor = when (run.status) {
                        "Success" -> palette.success
                        "Failed" -> palette.danger
                        else -> palette.amber
                    }

                    GlassCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                expandedId = if (expanded) -1L else run.id
                            },
                        cornerRadius = 18.dp
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${timeFormatter.format(Date(run.createdAt))} • ${run.provider}",
                                    color = palette.textSecondary,
                                    style = MaterialTheme.typography.labelMedium
                                )
                                StatusPill(label = run.status, color = statusColor)
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = run.command,
                                        color = palette.textPrimary,
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    Text(
                                        text = "${run.appLabel} • ${run.stepCount} steps • ${String.format("%.1fs", run.durationMs / 1000f)}",
                                        color = palette.textMuted,
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                                IconButton(
                                    onClick = { onRerunCommand(run.command) },
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(palette.cyanDeep.copy(alpha = 0.25f))
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Replay,
                                        contentDescription = "Re-run command",
                                        tint = palette.cyanPrimary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }

                            AnimatedVisibility(visible = expanded && item.steps.isNotEmpty()) {
                                Column(
                                    modifier = Modifier.padding(top = 10.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    item.steps.sortedBy { it.stepIndex }.forEach { step ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(palette.surfaceElevated)
                                                .padding(horizontal = 10.dp, vertical = 7.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            AnimatedStepCheck(
                                                completed = step.succeeded,
                                                failed = !step.succeeded,
                                                size = 16.dp
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = "${step.stepIndex}. ${step.description}",
                                                color = palette.textPrimary,
                                                style = MaterialTheme.typography.bodySmall
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
