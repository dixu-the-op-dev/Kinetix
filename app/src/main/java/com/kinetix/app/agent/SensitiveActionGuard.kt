package com.kinetix.app.agent

import com.kinetix.app.ai.AgentAction
import com.kinetix.app.ai.AgentActionType

/**
 * Flags potentially destructive, financial, or external-communication actions
 * so the floating confirmation banner prompts the user before execution.
 */
object SensitiveActionGuard {
    private val riskyKeywords = Regex(
        "\\b(pay|send|transfer|buy|purchase|checkout|delete|remove|uninstall|clear\\s*all|erase|factory\\s*reset|confirm\\s*order|place\\s*order|upi|submit\\s*payment)\\b",
        RegexOption.IGNORE_CASE
    )

    fun requiresConfirmation(action: AgentAction, targetNodeLabel: String?): Boolean {
        if (action.actionType != AgentActionType.CLICK_NODE) return false
        val hay = "${action.thought} ${targetNodeLabel.orEmpty()}"
        return riskyKeywords.containsMatchIn(hay)
    }
}
