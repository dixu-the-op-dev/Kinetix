package com.kinetix.app.ui.screens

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.kinetix.app.BuildConfig
import com.kinetix.app.ai.AiClientFactory
import com.kinetix.app.ai.AiProvider
import com.kinetix.app.ai.GeminiModelFetcher
import com.kinetix.app.ai.GroqModelFetcher
import com.kinetix.app.data.prefs.KinetixSettings
import com.kinetix.app.data.security.ApiKeyStore
import com.kinetix.app.ui.components.GlassCard
import com.kinetix.app.ui.components.IosSectionHeader
import com.kinetix.app.ui.components.StatusPill
import com.kinetix.app.ui.theme.LocalKinetixPalette
import com.kinetix.app.ui.theme.ThemeMode
import com.kinetix.app.util.PermissionHelper
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    settings: KinetixSettings,
    apiKeyStore: ApiKeyStore,
    accessibilityConnected: Boolean,
    onUpdateSettings: ((KinetixSettings) -> KinetixSettings) -> Unit,
    onToggleWakeWord: (Boolean) -> Unit,
    onToggleFloatingPill: (Boolean) -> Unit,
    onToggleGestureTab: (Boolean) -> Unit,
    onResetMiniTabBounds: () -> Unit,
    onRequestPermissions: () -> Unit
) {
    val palette = LocalKinetixPalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var apiKeyDraft by remember(settings.provider) {
        mutableStateOf(apiKeyStore.getKey(settings.provider))
    }
    var testStatus by remember(settings.provider) { mutableStateOf<String?>(null) }
    var testOk by remember(settings.provider) { mutableStateOf(false) }
    var modelMenuExpanded by remember { mutableStateOf(false) }
    var langMenuExpanded by remember { mutableStateOf(false) }
    var liveGroqModels by remember { mutableStateOf<List<String>>(AiProvider.GROQ.models) }
    var liveGeminiModels by remember { mutableStateOf<List<String>>(AiProvider.GEMINI.models) }

    val availableModels = if (settings.provider == AiProvider.GROQ) liveGroqModels else liveGeminiModels

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp)
            .padding(bottom = 128.dp)
    ) {
        // 1. AI PROVIDER SECTION (Gemini AQ. | Groq All Free Models)
        IosSectionHeader("AI Provider")
        GlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 22.dp) {
            Column(modifier = Modifier.padding(16.dp)) {
                // iOS Segmented Control
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF0A0D12))
                        .border(0.75.dp, palette.hairlineRim, RoundedCornerShape(14.dp))
                        .padding(3.dp)
                ) {
                    AiProvider.entries.forEach { provider ->
                        val selected = settings.provider == provider
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(11.dp))
                                .background(if (selected) palette.surfaceElevated else Color.Transparent)
                                .border(
                                    width = if (selected) 0.75.dp else 0.dp,
                                    color = if (selected) Color(0x44FFFFFF) else Color.Transparent,
                                    shape = RoundedCornerShape(11.dp)
                                )
                                .clickable {
                                    onUpdateSettings { it.copy(provider = provider) }
                                }
                                .padding(vertical = 9.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = provider.displayName,
                                color = if (selected) palette.cyanPrimary else palette.textSecondary,
                                style = MaterialTheme.typography.titleSmall
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                OutlinedTextField(
                    value = apiKeyDraft,
                    onValueChange = {
                        apiKeyDraft = it
                        apiKeyStore.setKey(settings.provider, it)
                        testStatus = null
                    },
                    label = { Text("${settings.provider.displayName} API Key") },
                    placeholder = {
                        Text(if (settings.provider == AiProvider.GEMINI) "AQ.…" else "gsk_…")
                    },
                    supportingText = {
                        Text(
                            text = if (settings.provider == AiProvider.GEMINI) {
                                "Supports new AQ. Auth Keys (x-goog-api-key header). Tap Sync to list live models."
                            } else {
                                "Includes all Groq free-tier models. Tap Sync to pull live account models."
                            },
                            color = palette.textMuted,
                            style = MaterialTheme.typography.labelSmall
                        )
                    },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = palette.cyanPrimary,
                        unfocusedBorderColor = palette.hairlineRim,
                        focusedTextColor = palette.textPrimary,
                        unfocusedTextColor = palette.textPrimary,
                        cursorColor = palette.cyanPrimary
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(10.dp))

                // Model Picker Dropdown + Sync Live (both Gemini & Groq) + Test API
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        OutlinedButton(
                            onClick = { modelMenuExpanded = true },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = settings.activeModel,
                                color = palette.textPrimary,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1
                            )
                        }
                        DropdownMenu(
                            expanded = modelMenuExpanded,
                            onDismissRequest = { modelMenuExpanded = false }
                        ) {
                            availableModels.forEach { m ->
                                DropdownMenuItem(
                                    text = { Text(m) },
                                    onClick = {
                                        onUpdateSettings { s ->
                                            if (s.provider == AiProvider.GEMINI) s.copy(geminiModel = m)
                                            else s.copy(groqModel = m)
                                        }
                                        modelMenuExpanded = false
                                    }
                                )
                            }
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            val providerName = settings.provider.displayName
                            testStatus = "Syncing $providerName models…"
                            scope.launch {
                                val res = if (settings.provider == AiProvider.GROQ) {
                                    GroqModelFetcher.fetchLiveModels(apiKeyDraft.trim())
                                } else {
                                    GeminiModelFetcher.fetchLiveModels(apiKeyDraft.trim())
                                }
                                res.onSuccess { list ->
                                    if (settings.provider == AiProvider.GROQ) liveGroqModels = list
                                    else liveGeminiModels = list
                                    onUpdateSettings { s ->
                                        if (s.provider == AiProvider.GEMINI && !list.contains(s.geminiModel)) {
                                            s.copy(geminiModel = list.first())
                                        } else if (s.provider == AiProvider.GROQ && !list.contains(s.groqModel)) {
                                            s.copy(groqModel = list.first())
                                        } else s
                                    }
                                    testOk = true
                                    testStatus = "Synced ${list.size} $providerName models"
                                }.onFailure { err ->
                                    testOk = false
                                    testStatus = err.message ?: "Sync failed"
                                }
                            }
                        },
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Sync", color = palette.cyanBright, style = MaterialTheme.typography.labelMedium)
                    }

                    Button(
                        onClick = {
                            testStatus = "Testing…"
                            scope.launch {
                                val client = AiClientFactory.create(
                                    settings.provider,
                                    apiKeyDraft.trim(),
                                    settings.activeModel
                                )
                                val result = client.testConnection()
                                testOk = result.isSuccess
                                testStatus = result.getOrElse { it.message ?: "Connection failed" }
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.cyanPrimary,
                            contentColor = palette.background
                        )
                    ) {
                        Text("Test", style = MaterialTheme.typography.labelMedium)
                    }
                }

                if (!testStatus.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = testStatus!!,
                        color = if (testOk) palette.success else palette.amber,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(18.dp))

        // 2. VOICE & WAKE WORD SECTION
        IosSectionHeader("Voice & Wake Word")
        GlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 22.dp) {
            Column(modifier = Modifier.padding(vertical = 4.dp)) {
                SettingsSwitchRow(
                    title = "Wake Word Detection",
                    subtitle = "Listen for \"${settings.wakePhrase}\"",
                    checked = settings.wakeWordEnabled,
                    onCheckedChange = { v ->
                        onUpdateSettings { it.copy(wakeWordEnabled = v) }
                        onToggleWakeWord(v)
                    }
                )
                HorizontalDivider(thickness = 0.5.dp, color = palette.hairlineRim, modifier = Modifier.padding(horizontal = 16.dp))
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                    OutlinedTextField(
                        value = settings.wakePhrase,
                        onValueChange = { v -> onUpdateSettings { it.copy(wakePhrase = v) } },
                        label = { Text("Wake Phrase") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = palette.cyanPrimary,
                            unfocusedBorderColor = palette.hairlineRim,
                            focusedTextColor = palette.textPrimary,
                            unfocusedTextColor = palette.textPrimary
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Speech Language", color = palette.textPrimary, style = MaterialTheme.typography.titleSmall)
                        Box {
                            OutlinedButton(onClick = { langMenuExpanded = true }, shape = RoundedCornerShape(12.dp)) {
                                Text(settings.speechLanguage, color = palette.cyanPrimary)
                            }
                            DropdownMenu(
                                expanded = langMenuExpanded,
                                onDismissRequest = { langMenuExpanded = false }
                            ) {
                                listOf("en-IN", "hi-IN", "en-US").forEach { tag ->
                                    DropdownMenuItem(
                                        text = { Text(tag) },
                                        onClick = {
                                            onUpdateSettings { it.copy(speechLanguage = tag) }
                                            langMenuExpanded = false
                                        }
                                    )
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Max Steps per Task", color = palette.textPrimary, style = MaterialTheme.typography.titleSmall)
                        Text("${settings.maxSteps}", color = palette.cyanPrimary, style = MaterialTheme.typography.labelMedium)
                    }
                    Slider(
                        value = settings.maxSteps.toFloat(),
                        onValueChange = { v -> onUpdateSettings { it.copy(maxSteps = v.toInt()) } },
                        valueRange = 5f..15f,
                        steps = 9,
                        colors = SliderDefaults.colors(thumbColor = palette.cyanPrimary, activeTrackColor = palette.cyanPrimary)
                    )
                }
                HorizontalDivider(thickness = 0.5.dp, color = palette.hairlineRim, modifier = Modifier.padding(horizontal = 16.dp))
                SettingsSwitchRow(
                    title = "Audio Chime",
                    subtitle = "Play subtle chime on wake & done",
                    checked = settings.audioChimeEnabled,
                    onCheckedChange = { v -> onUpdateSettings { it.copy(audioChimeEnabled = v) } }
                )
            }
        }

        Spacer(modifier = Modifier.height(18.dp))

        // 3. DYNAMIC ISLAND & OVERLAYS
        IosSectionHeader("Dynamic Island & Overlays")
        GlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 22.dp) {
            Column(modifier = Modifier.padding(vertical = 4.dp)) {
                SettingsSwitchRow(
                    title = "Dynamic Island Voice Bar",
                    subtitle = "iOS-style morphing pill over all apps",
                    checked = settings.floatingPillEnabled,
                    onCheckedChange = { v ->
                        onUpdateSettings { it.copy(floatingPillEnabled = v) }
                        onToggleFloatingPill(v)
                    }
                )
                HorizontalDivider(thickness = 0.5.dp, color = palette.hairlineRim, modifier = Modifier.padding(horizontal = 16.dp))
                SettingsSwitchRow(
                    title = "Floating Gesture Mini-Tab",
                    subtitle = "Bottom-right resizable Camera + 21-pt hand",
                    checked = settings.floatingGestureTabEnabled,
                    onCheckedChange = { v ->
                        onUpdateSettings { it.copy(floatingGestureTabEnabled = v) }
                        onToggleGestureTab(v)
                    }
                )
                HorizontalDivider(thickness = 0.5.dp, color = palette.hairlineRim, modifier = Modifier.padding(horizontal = 16.dp))
                SettingsSwitchRow(
                    title = "Low-RAM Lite Mode",
                    subtitle = "Optimized for ~3 GB RAM devices (default ON)",
                    checked = settings.lowRamLiteMode,
                    onCheckedChange = { v -> onUpdateSettings { it.copy(lowRamLiteMode = v) } }
                )
                HorizontalDivider(thickness = 0.5.dp, color = palette.hairlineRim, modifier = Modifier.padding(horizontal = 16.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Gesture FPS Cap", color = palette.textPrimary, style = MaterialTheme.typography.titleSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(15, 24, 30).forEach { fps ->
                            val selected = settings.gestureFpsCap == fps
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (selected) palette.cyanDeep.copy(alpha = 0.35f) else palette.pillInactive)
                                    .border(
                                        0.75.dp,
                                        if (selected) palette.cyanPrimary else palette.hairlineRim,
                                        RoundedCornerShape(10.dp)
                                    )
                                    .clickable { onUpdateSettings { it.copy(gestureFpsCap = fps) } }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Text("$fps", color = if (selected) palette.cyanPrimary else palette.textSecondary)
                            }
                        }
                    }
                }
                HorizontalDivider(thickness = 0.5.dp, color = palette.hairlineRim, modifier = Modifier.padding(horizontal = 16.dp))
                Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                    OutlinedButton(
                        onClick = onResetMiniTabBounds,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Reset Mini-Tab Position & Size", color = palette.textPrimary)
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(18.dp))

        // 4. SYSTEM & PERMISSIONS
        IosSectionHeader("System & Permissions")
        GlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 22.dp) {
            Column(modifier = Modifier.padding(vertical = 4.dp)) {
                PermissionRow("Accessibility Service", accessibilityConnected) {
                    PermissionHelper.openAccessibilitySettings(context)
                }
                HorizontalDivider(thickness = 0.5.dp, color = palette.hairlineRim, modifier = Modifier.padding(horizontal = 16.dp))
                PermissionRow("Display Over Other Apps", PermissionHelper.hasOverlay(context)) {
                    PermissionHelper.openOverlaySettings(context)
                }
                HorizontalDivider(thickness = 0.5.dp, color = palette.hairlineRim, modifier = Modifier.padding(horizontal = 16.dp))
                PermissionRow("Microphone", PermissionHelper.hasMicrophone(context)) {
                    onRequestPermissions()
                }
                HorizontalDivider(thickness = 0.5.dp, color = palette.hairlineRim, modifier = Modifier.padding(horizontal = 16.dp))
                PermissionRow("Camera", PermissionHelper.hasCamera(context)) {
                    onRequestPermissions()
                }
                HorizontalDivider(thickness = 0.5.dp, color = palette.hairlineRim, modifier = Modifier.padding(horizontal = 16.dp))
                PermissionRow("Notifications", PermissionHelper.hasNotifications(context)) {
                    onRequestPermissions()
                }
                HorizontalDivider(thickness = 0.5.dp, color = palette.hairlineRim, modifier = Modifier.padding(horizontal = 16.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Appearance", color = palette.textPrimary, style = MaterialTheme.typography.titleSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ThemeMode.entries.forEach { mode ->
                            val selected = settings.themeMode == mode
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (selected) palette.cyanDeep.copy(alpha = 0.35f) else palette.pillInactive)
                                    .border(
                                        0.75.dp,
                                        if (selected) palette.cyanPrimary else palette.hairlineRim,
                                        RoundedCornerShape(10.dp)
                                    )
                                    .clickable { onUpdateSettings { it.copy(themeMode = mode) } }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    mode.label,
                                    color = if (selected) palette.cyanPrimary else palette.textSecondary,
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = "KINETIX v${BuildConfig.VERSION_NAME} • ${if (accessibilityConnected) "Agent Enabled" else "Accessibility Off"}",
            color = palette.textMuted,
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.align(Alignment.CenterHorizontally)
        )
    }
}

@Composable
private fun SettingsSwitchRow(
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
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = palette.textPrimary, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, color = palette.textSecondary, style = MaterialTheme.typography.bodySmall)
        }
        Spacer(modifier = Modifier.width(12.dp))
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

@Composable
private fun PermissionRow(
    title: String,
    granted: Boolean,
    onClick: () -> Unit
) {
    val palette = LocalKinetixPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, color = palette.textPrimary, style = MaterialTheme.typography.titleSmall)
        StatusPill(
            label = if (granted) "Granted" else "Enable",
            color = if (granted) palette.success else palette.amber
        )
    }
}
