package com.kinetix.app

import com.kinetix.app.agent.SensitiveActionGuard
import com.kinetix.app.ai.AgentAction
import com.kinetix.app.ai.AgentActionType
import com.kinetix.app.ai.AgentJsonParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AiPlannerParserTest {

    @Test
    fun parsesGeminiJsonResponseCleanly() {
        val geminiBody = """
            {
              "candidates": [{
                "content": {
                  "parts": [{
                    "text": "{\"thought\":\"Tap search icon\",\"action\":\"CLICK_NODE\",\"nodeId\":7}"
                  }]
                }
              }]
            }
        """.trimIndent()

        val action = AgentJsonParser.parseGeminiResponseBody(geminiBody)
        assertEquals(AgentActionType.CLICK_NODE, action.actionType)
        assertEquals(7, action.nodeId)
        assertEquals("Tap search icon", action.thought)
    }

    @Test
    fun parsesGroqJsonResponseWithCodeFenceAndSanitizesFields() {
        val groqBody = """
            {
              "choices": [{
                "message": {
                  "content": "```json\n{\"thought\":\"Open YouTube\",\"action\":\"open_app\",\"packageName\":\"com.google.android.youtube\",\"direction\":\"SIDEWAYS\"}\n```"
                }
              }]
            }
        """.trimIndent()

        val action = AgentJsonParser.parseGroqResponseBody(groqBody)
        assertEquals(AgentActionType.OPEN_APP, action.actionType)
        assertEquals("com.google.android.youtube", action.packageName)
        assertNull(action.direction)
    }

    @Test
    fun sanitizesUnsafePackageNameAndUnknownAction() {
        val raw = """{"thought":"bad","action":"EXEC_SHELL","packageName":"rm -rf /;"}"""
        val action = AgentJsonParser.parseActionJson(raw)
        assertEquals(AgentActionType.FAIL, action.actionType)
        assertNull(action.packageName)
    }

    @Test
    fun sensitiveActionGuardFlagsPaySendAndDelete() {
        val payAction = AgentAction(thought = "Proceed to checkout", action = "CLICK_NODE", nodeId = 4)
        assertTrue(SensitiveActionGuard.requiresConfirmation(payAction, "Pay ₹499"))

        val sendAction = AgentAction(thought = "Send message", action = "CLICK_NODE", nodeId = 5)
        assertTrue(SensitiveActionGuard.requiresConfirmation(sendAction, "Send"))

        val safeAction = AgentAction(thought = "Open settings", action = "CLICK_NODE", nodeId = 2)
        assertFalse(SensitiveActionGuard.requiresConfirmation(safeAction, "Wi-Fi"))
    }
}
