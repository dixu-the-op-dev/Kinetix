package com.kinetix.app.agent

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import com.kinetix.app.ai.AgentAction
import com.kinetix.app.ai.AgentActionType
import com.kinetix.app.ai.AiClientFactory
import com.kinetix.app.ai.PlannerRequest
import com.kinetix.app.data.db.AgentRunEntity
import com.kinetix.app.data.db.AgentStepEntity
import com.kinetix.app.data.db.HistoryDao
import com.kinetix.app.data.prefs.KinetixPreferences
import com.kinetix.app.data.security.ApiKeyStore
import com.kinetix.app.service.KinetixAccessibilityService
import com.kinetix.app.ui.components.JarvisState
import com.kinetix.app.ui.overlay.OverlayController
import com.kinetix.app.util.ChimePlayer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/**
 * Autonomous multi-step AI voice agent loop powered by Gemini OR Groq.
 * Captures compact UI tree -> asks AI planner -> checks SensitiveActionGuard ->
 * executes via KinetixAccessibilityService -> waits 900-1300ms settle -> logs to Room DB.
 */
class AgentOrchestrator(
    private val context: Context,
    private val prefs: KinetixPreferences,
    private val keyStore: ApiKeyStore,
    private val historyDao: HistoryDao
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var activeJob: Job? = null

    fun isRunning(): Boolean = activeJob?.isActive == true

    fun stop() {
        activeJob?.cancel()
        activeJob = null
        AgentRuntimeState.setPendingConfirmation(null)
        OverlayController.hideConfirmationBanner()
        AgentRuntimeState.setJarvisState(JarvisState.IDLE, "Stopped")
    }

    fun executeCommand(command: String) {
        val cleaned = command.trim()
        if (cleaned.isEmpty()) return
        stop()

        activeJob = scope.launch {
            val startTime = System.currentTimeMillis()
            val settings = prefs.settings.first()
            val apiKey = keyStore.getKey(settings.provider)
            val model = settings.activeModel

            if (apiKey.isBlank()) {
                AgentRuntimeState.setJarvisState(
                    JarvisState.ERROR,
                    "Add ${settings.provider.displayName} API key in Settings"
                )
                OverlayController.updateVoicePill(
                    JarvisState.ERROR,
                    "Missing ${settings.provider.displayName} API key",
                    0f
                )
                return@launch
            }

            val accService = KinetixAccessibilityService.instance
            if (accService == null) {
                AgentRuntimeState.setJarvisState(
                    JarvisState.ERROR,
                    "Enable Accessibility Service first"
                )
                OverlayController.updateVoicePill(JarvisState.ERROR, "Accessibility Off", 0f)
                return@launch
            }

            val client = AiClientFactory.create(settings.provider, apiKey, model)
            val runId = historyDao.insertRun(
                AgentRunEntity(
                    command = cleaned,
                    appLabel = "System",
                    provider = settings.provider.displayName,
                    model = model,
                    status = "Running",
                    stepCount = 0,
                    durationMs = 0L
                )
            )

            val launchableAppsHint = buildLaunchableAppsHint()
            val stepsUi = mutableListOf<PlanStepUi>()
            val previousSteps = mutableListOf<String>()
            var lastAppLabel = "System"
            var finalStatus = "Stopped"

            try {
                AgentRuntimeState.setTranscript(cleaned)
                AgentRuntimeState.setSteps(emptyList())

                for (stepIdx in 1..settings.maxSteps) {
                    val label = "Step $stepIdx/${settings.maxSteps} • Thinking…"
                    AgentRuntimeState.setJarvisState(JarvisState.THINKING, label)
                    OverlayController.updateVoicePill(JarvisState.THINKING, label, 0f)

                    val captured = accService.captureUiSnapshot()
                    if (captured.packageName.isNotEmpty() && captured.packageName != context.packageName) {
                        lastAppLabel = resolveAppLabel(captured.packageName)
                    }

                    val request = PlannerRequest(
                        userCommand = cleaned,
                        uiTreeJson = captured.snapshot.json,
                        currentPackage = captured.packageName,
                        stepIndex = stepIdx,
                        maxSteps = settings.maxSteps,
                        previousSteps = previousSteps.takeLast(6),
                        installedAppsHint = launchableAppsHint
                    )

                    val actionResult = client.planNextAction(request)
                    val action = actionResult.getOrElse { err ->
                        finalStatus = "Failed"
                        AgentRuntimeState.setJarvisState(JarvisState.ERROR, err.message ?: "AI planner error")
                        OverlayController.updateVoicePill(JarvisState.ERROR, "Planner Error", 0f)
                        historyDao.insertStep(
                            AgentStepEntity(runId = runId, stepIndex = stepIdx, action = "ERROR", description = err.message ?: "Error", succeeded = false)
                        )
                        return@launch
                    }

                    val stepLabel = formatStepLabel(action, captured.nodeLabels)
                    val currentStepUi = PlanStepUi(index = stepIdx, label = stepLabel, action = action.action, status = StepStatus.ACTIVE)
                    stepsUi.add(currentStepUi)
                    AgentRuntimeState.setSteps(stepsUi.toList())

                    // Safety confirmation gate for destructive/payment/send actions
                    val targetLabel = action.nodeId?.let { captured.nodeLabels[it] }
                    if (SensitiveActionGuard.requiresConfirmation(action, targetLabel)) {
                        val confirmed = requestUserConfirmation(
                            title = "Confirm Action",
                            description = "KINETIX wants to tap \"${targetLabel ?: action.thought}\". Proceed?"
                        )
                        if (!confirmed) {
                            stepsUi[stepsUi.lastIndex] = currentStepUi.copy(status = StepStatus.FAILED)
                            AgentRuntimeState.setSteps(stepsUi.toList())
                            finalStatus = "Stopped"
                            AgentRuntimeState.setJarvisState(JarvisState.IDLE, "Cancelled by user")
                            OverlayController.updateVoicePill(JarvisState.IDLE, "Cancelled", 0f)
                            break
                        }
                    }

                    val execLabel = "Step $stepIdx/${settings.maxSteps} • $stepLabel"
                    AgentRuntimeState.setJarvisState(JarvisState.EXECUTING, execLabel)
                    OverlayController.updateVoicePill(JarvisState.EXECUTING, execLabel, 0f)

                    when (action.actionType) {
                        AgentActionType.DONE -> {
                            stepsUi[stepsUi.lastIndex] = currentStepUi.copy(status = StepStatus.DONE)
                            AgentRuntimeState.setSteps(stepsUi.toList())
                            historyDao.insertStep(AgentStepEntity(runId = runId, stepIndex = stepIdx, action = "DONE", description = stepLabel, succeeded = true))
                            finalStatus = "Success"
                            if (settings.audioChimeEnabled) ChimePlayer.playDoneChime()
                            val doneText = action.text?.take(42) ?: "Done!"
                            AgentRuntimeState.setJarvisState(JarvisState.SUCCESS, doneText)
                            OverlayController.updateVoicePill(JarvisState.SUCCESS, doneText, 0f)
                            break
                        }
                        AgentActionType.FAIL -> {
                            stepsUi[stepsUi.lastIndex] = currentStepUi.copy(status = StepStatus.FAILED)
                            AgentRuntimeState.setSteps(stepsUi.toList())
                            historyDao.insertStep(AgentStepEntity(runId = runId, stepIndex = stepIdx, action = "FAIL", description = stepLabel, succeeded = false))
                            finalStatus = "Failed"
                            val failText = action.text?.take(42) ?: "Could not complete"
                            AgentRuntimeState.setJarvisState(JarvisState.ERROR, failText)
                            OverlayController.updateVoicePill(JarvisState.ERROR, failText, 0f)
                            break
                        }
                        else -> {
                            val ok = accService.executeAgentAction(action, captured.nodeBounds)
                            stepsUi[stepsUi.lastIndex] = currentStepUi.copy(status = if (ok) StepStatus.DONE else StepStatus.FAILED)
                            AgentRuntimeState.setSteps(stepsUi.toList())
                            historyDao.insertStep(AgentStepEntity(runId = runId, stepIndex = stepIdx, action = action.action, description = stepLabel, succeeded = ok))
                            previousSteps.add("$stepIdx. ${action.action}: $stepLabel (${if (ok) "ok" else "failed"})")
                            // Settle wait between 900-1300ms so target app UI updates
                            delay(if (action.actionType == AgentActionType.OPEN_APP) 1300L else 1000L)
                        }
                    }
                }
            } catch (_: CancellationException) {
                finalStatus = "Stopped"
            } finally {
                historyDao.finishRun(
                    runId = runId,
                    status = finalStatus,
                    stepCount = stepsUi.size,
                    durationMs = System.currentTimeMillis() - startTime,
                    appLabel = lastAppLabel
                )
            }
        }
    }

    private suspend fun requestUserConfirmation(title: String, description: String): Boolean =
        suspendCancellableCoroutine { cont ->
            val pending = PendingConfirmation(
                title = title,
                description = description,
                onConfirm = {
                    AgentRuntimeState.setPendingConfirmation(null)
                    if (cont.isActive) cont.resume(true)
                },
                onCancel = {
                    AgentRuntimeState.setPendingConfirmation(null)
                    if (cont.isActive) cont.resume(false)
                }
            )
            AgentRuntimeState.setPendingConfirmation(pending)
            OverlayController.showConfirmationBanner(context, pending)
            cont.invokeOnCancellation {
                AgentRuntimeState.setPendingConfirmation(null)
                OverlayController.hideConfirmationBanner()
            }
        }

    private fun formatStepLabel(action: AgentAction, nodeLabels: Map<Int, String>): String {
        return when (action.actionType) {
            AgentActionType.OPEN_APP -> "Open ${action.packageName?.substringAfterLast('.')?.replaceFirstChar { it.uppercase() } ?: "app"}"
            AgentActionType.CLICK_NODE -> "Tap ${action.nodeId?.let { nodeLabels[it] } ?: action.thought.take(28)}"
            AgentActionType.TYPE_TEXT -> "Type \"${action.text.orEmpty().take(24)}\""
            AgentActionType.SCROLL -> "Scroll ${action.direction ?: "DOWN"}"
            AgentActionType.PRESS_BACK -> "Press Back"
            AgentActionType.PRESS_HOME -> "Go Home"
            AgentActionType.WAIT -> "Wait"
            AgentActionType.DONE -> action.text?.take(36) ?: "Completed"
            AgentActionType.FAIL -> action.text?.take(36) ?: "Failed"
        }
    }

    private fun buildLaunchableAppsHint(): String {
        return runCatching {
            val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val pm = context.packageManager
            val resolved = pm.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)
            resolved.take(25).joinToString(", ") { ri ->
                val label = ri.loadLabel(pm).toString()
                "$label=${ri.activityInfo.packageName}"
            }
        }.getOrDefault("")
    }

    private fun resolveAppLabel(pkg: String): String {
        return runCatching {
            val info = context.packageManager.getApplicationInfo(pkg, 0)
            context.packageManager.getApplicationLabel(info).toString()
        }.getOrDefault(pkg.substringAfterLast('.').replaceFirstChar { it.uppercase() })
    }
}
