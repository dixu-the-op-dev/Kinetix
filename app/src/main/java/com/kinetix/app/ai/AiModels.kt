package com.kinetix.app.ai

import kotlinx.serialization.Serializable

enum class AiProvider(val displayName: String, val models: List<String>) {
    GEMINI(
        displayName = "Gemini",
        models = listOf(
            "gemini-3.5-flash-lite",
            "gemini-3.8-flash",
            "gemini-helium",
            "gemini-3.5-flash",
            "gemini-3.1-flash-lite",
            "gemini-4-neon",
            "gemini-4-carbon"
        )
    ),
    GROQ(
        displayName = "Groq",
        models = listOf(
            "openai/gpt-oss-120b",
            "openai/gpt-oss-20b",
            "qwen/qwen3.8-27b",
            "qwen/qwen3-32b",
            "llama-3.3-70b-versatile",
            "llama-3.1-8b-instant",
            "meta-llama/llama-4-scout-17b-16e-instruct",
            "meta-llama/llama-4-maverick-17b-128e-instruct",
            "deepseek-r1-distill-llama-70b",
            "gemma2-9b-it",
            "mixtral-8x7b-32768"
        )
    )
}

enum class AgentActionType {
    OPEN_APP,
    CLICK_NODE,
    TYPE_TEXT,
    SCROLL,
    PRESS_BACK,
    PRESS_HOME,
    WAIT,
    DONE,
    FAIL;

    companion object {
        fun fromRaw(raw: String?): AgentActionType {
            return entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: FAIL
        }
    }
}

@Serializable
data class AgentAction(
    val thought: String = "",
    val action: String = "FAIL",
    val nodeId: Int? = null,
    val text: String? = null,
    val packageName: String? = null,
    val direction: String? = null
) {
    val actionType: AgentActionType
        get() = AgentActionType.fromRaw(action)

    fun sanitized(): AgentAction {
        val normalizedAction = AgentActionType.fromRaw(action).name
        val safeDirection = when (direction?.trim()?.uppercase()) {
            "UP" -> "UP"
            "DOWN" -> "DOWN"
            else -> if (normalizedAction == AgentActionType.SCROLL.name) "DOWN" else null
        }
        val safePkg = packageName?.trim()?.takeIf {
            it.matches(Regex("^[a-zA-Z0-9._]{2,120}$"))
        }
        return copy(
            thought = thought.trim().take(240),
            action = normalizedAction,
            nodeId = nodeId?.takeIf { it in 1..200 },
            text = text?.take(500),
            packageName = safePkg,
            direction = safeDirection
        )
    }
}

data class PlannerRequest(
    val userCommand: String,
    val uiTreeJson: String,
    val currentPackage: String,
    val stepIndex: Int,
    val maxSteps: Int,
    val previousSteps: List<String>,
    val installedAppsHint: String
)

interface AiPlannerClient {
    suspend fun planNextAction(request: PlannerRequest): Result<AgentAction>
    suspend fun testConnection(): Result<String>
}
