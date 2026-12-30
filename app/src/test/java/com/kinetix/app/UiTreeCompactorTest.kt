package com.kinetix.app

import com.kinetix.app.agent.RawUiNode
import com.kinetix.app.agent.UiTreeCompactor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UiTreeCompactorTest {

    private fun node(
        text: String? = null,
        desc: String? = null,
        viewId: String? = null,
        visible: Boolean = true,
        enabled: Boolean = true,
        clickable: Boolean = true,
        editable: Boolean = false,
        scrollable: Boolean = false,
        password: Boolean = false
    ) = RawUiNode(
        text = text,
        contentDescription = desc,
        className = "android.widget.Button",
        viewId = viewId,
        isVisible = visible,
        isEnabled = enabled,
        isClickable = clickable,
        isEditable = editable,
        isScrollable = scrollable,
        isPassword = password,
        left = 0, top = 0, right = 100, bottom = 50
    )

    @Test
    fun stripsPasswordAndSensitiveEditableNodes() {
        val raw = listOf(
            node(text = "Login", clickable = true),
            node(text = "mySecret123", editable = true, password = true),
            node(text = "123456", desc = "Enter OTP", editable = true),
            node(text = "999", viewId = "com.bank:id/cvv_input", editable = true),
            node(text = "Search", editable = true)
        )

        val result = UiTreeCompactor.compact(raw)
        assertEquals(2, result.nodes.size)
        assertEquals("Login", result.nodes[0].text)
        assertEquals("Search", result.nodes[1].text)
        assertFalse(result.json.contains("mySecret123"))
        assertFalse(result.json.contains("123456"))
        assertFalse(result.json.contains("999"))
    }

    @Test
    fun ignoresInvisibleDisabledAndCapsAtSixtyNodes() {
        val raw = mutableListOf<RawUiNode>()
        raw.add(node(text = "Hidden", visible = false))
        raw.add(node(text = "Disabled", enabled = false))
        repeat(80) { i -> raw.add(node(text = "Item $i")) }

        val result = UiTreeCompactor.compact(raw)
        assertEquals(UiTreeCompactor.MAX_NODES, result.nodes.size)
        assertEquals(1, result.nodes.first().id)
        assertEquals(60, result.nodes.last().id)
        assertTrue(result.nodes.none { it.text == "Hidden" || it.text == "Disabled" })
    }
}
