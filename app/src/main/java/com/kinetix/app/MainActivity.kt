package com.kinetix.app

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.kinetix.app.agent.AgentRuntimeState
import com.kinetix.app.data.prefs.KinetixSettings
import com.kinetix.app.service.GestureOverlayService
import com.kinetix.app.service.WakeWordService
import com.kinetix.app.ui.components.FloatingPillNavBar
import com.kinetix.app.ui.components.KinetixTab
import com.kinetix.app.ui.components.StatusPill
import com.kinetix.app.ui.overlay.OverlayController
import com.kinetix.app.ui.screens.AgentScreen
import com.kinetix.app.ui.screens.GesturesScreen
import com.kinetix.app.ui.screens.HistoryScreen
import com.kinetix.app.ui.screens.SettingsScreen
import com.kinetix.app.ui.theme.KinetixTheme
import com.kinetix.app.ui.theme.LocalKinetixPalette
import com.kinetix.app.util.PermissionHelper
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as KinetixApp

        setContent {
            val settings by app.preferences.settings.collectAsState(initial = KinetixSettings())
            KinetixTheme(themeMode = settings.themeMode) {
                KinetixRootApp(app = app, settings = settings)
            }
        }
    }
}

@Composable
private fun KinetixRootApp(app: KinetixApp, settings: KinetixSettings) {
    val palette = LocalKinetixPalette.current
    val scope = rememberCoroutineScope()
    var selectedTab by remember { mutableStateOf(KinetixTab.AGENT) }
    val accConnected by AgentRuntimeState.isAccessibilityConnected.collectAsState()
    val wakeRunning by AgentRuntimeState.isWakeWordRunning.collectAsState()
    val runs by app.database.historyDao().observeRunsWithSteps().collectAsState(initial = emptyList())

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { }

    fun requestCorePermissions() {
        val perms = buildList {
            add(Manifest.permission.RECORD_AUDIO)
            add(Manifest.permission.CAMERA)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        permissionLauncher.launch(perms.toTypedArray())
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
            .statusBarsPadding()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Compact Top Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "KINETIX",
                    color = palette.textPrimary,
                    style = MaterialTheme.typography.headlineSmall
                )
                val (badgeLabel, badgeColor) = when {
                    wakeRunning -> "Wake Active" to palette.cyanPrimary
                    !accConnected -> "Accessibility Off" to palette.amber
                    else -> "Ready" to palette.success
                }
                StatusPill(label = badgeLabel, color = badgeColor)
            }

            Box(modifier = Modifier.weight(1f)) {
                when (selectedTab) {
                    KinetixTab.AGENT -> AgentScreen(
                        settings = settings,
                        onSummonVoice = {
                            if (!PermissionHelper.hasMicrophone(app)) {
                                requestCorePermissions()
                            } else {
                                app.startOneShotVoiceListen()
                            }
                        },
                        onRunCommand = { cmd -> app.orchestrator.executeCommand(cmd) },
                        onStopAgent = { app.orchestrator.stop() },
                        onOpenAccessibilitySettings = { PermissionHelper.openAccessibilitySettings(app) }
                    )
                    KinetixTab.GESTURES -> GesturesScreen(
                        settings = settings,
                        onUpdateSettings = { block -> scope.launch { app.preferences.update(block) } },
                        onToggleMiniTab = { enable ->
                            if (enable) {
                                if (!PermissionHelper.hasCamera(app)) {
                                    requestCorePermissions()
                                } else {
                                    GestureOverlayService.start(app)
                                    scope.launch { app.preferences.update { it.copy(floatingGestureTabEnabled = true) } }
                                }
                            } else {
                                GestureOverlayService.stop(app)
                                scope.launch { app.preferences.update { it.copy(floatingGestureTabEnabled = false) } }
                            }
                        }
                    )
                    KinetixTab.HISTORY -> HistoryScreen(
                        runs = runs,
                        onRerunCommand = { cmd ->
                            selectedTab = KinetixTab.AGENT
                            app.orchestrator.executeCommand(cmd)
                        },
                        onClearHistory = { scope.launch { app.database.historyDao().clearAll() } }
                    )
                    KinetixTab.SETTINGS -> SettingsScreen(
                        settings = settings,
                        apiKeyStore = app.apiKeyStore,
                        accessibilityConnected = accConnected,
                        onUpdateSettings = { block -> scope.launch { app.preferences.update(block) } },
                        onToggleWakeWord = { enable ->
                            if (enable) {
                                if (!PermissionHelper.hasMicrophone(app)) requestCorePermissions()
                                else WakeWordService.start(app)
                            } else {
                                WakeWordService.stop(app)
                            }
                        },
                        onToggleFloatingPill = { enable ->
                            if (enable) {
                                OverlayController.showVoicePill(
                                    context = app,
                                    prefs = app.preferences,
                                    onTapSummon = { app.startOneShotVoiceListen() },
                                    onStopDismiss = { app.orchestrator.stop() }
                                )
                            } else {
                                OverlayController.hideVoicePill()
                            }
                        },
                        onToggleGestureTab = { enable ->
                            if (enable) {
                                if (!PermissionHelper.hasCamera(app)) requestCorePermissions()
                                else GestureOverlayService.start(app)
                            } else {
                                GestureOverlayService.stop(app)
                            }
                        },
                        onResetMiniTabBounds = {
                            scope.launch {
                                app.preferences.resetMiniTabBounds()
                                OverlayController.hideGestureMiniTab()
                            }
                        },
                        onRequestPermissions = { requestCorePermissions() }
                    )
                }
            }
        }

        // Floating iOS-27 liquid glass bottom pill navigation bar
        FloatingPillNavBar(
            selectedTab = selectedTab,
            onSelect = { selectedTab = it },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
        )
    }
}
