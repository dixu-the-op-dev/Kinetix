package com.kinetix.app.agent

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Platform-independent representation of a raw UI accessibility node
 * so compaction & security filtering can be thoroughly unit tested on JVM.
 */
data class RawUiNode(
    val text: String?,
    val contentDescription: String?,
    val className: String?,
    val viewId: String?,
    val isVisible: Boolean,
    val isEnabled: Boolean,
    val isClickable: Boolean,
    val isEditable: Boolean,
    val isScrollable: Boolean,
    val isPassword: Boolean,
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int
)

@Serializable
data class CompactUiNode(
    val id: Int,
    val cls: String,
    val text: String? = null,
    val desc: String? = null,
    val act: String, // c=click, e=edit, s=scroll
    val bounds: List<Int>
)

data class CompactedUiSnapshot(
    val nodes: List<CompactUiNode>,
    val json: String
)

/**
 * Compacts visible, enabled, interactive Accessibility nodes into IDs 1..N (max 60)
 * while strictly stripping password fields and sensitive hints (CVV/OTP/PIN).
 */
object UiTreeCompactor {
    private val json = Json { encodeDefaults = false }
    private val sensitivePattern = Regex(
        "(?<![a-zA-Z0-9])(password|passcode|otp|cvv|pin|card[\\s_-]*number|secret)(?![a-zA-Z0-9])",
        RegexOption.IGNORE_CASE
    )

    const val MAX_NODES = 60

    fun compact(rawNodes: List<RawUiNode>): CompactedUiSnapshot {
        val compactList = mutableListOf<CompactUiNode>()
        var nextId = 1

        for (raw in rawNodes) {
            if (compactList.size >= MAX_NODES) break
            if (!raw.isVisible || !raw.isEnabled) continue
            if (raw.isPassword) continue
            if (!raw.isClickable && !raw.isEditable && !raw.isScrollable) continue

            val combinedLabel = "${raw.text.orEmpty()} ${raw.contentDescription.orEmpty()} ${raw.viewId.orEmpty()}"
            if (raw.isEditable && sensitivePattern.containsMatchIn(combinedLabel)) {
                // Strictly strip sensitive editable input text
                continue
            }

            val shortClass = raw.className?.substringAfterLast('.')?.take(20) ?: "View"
            val actFlags = buildString {
                if (raw.isClickable) append('c')
                if (raw.isEditable) append('e')
                if (raw.isScrollable) append('s')
            }
            val safeText = raw.text?.trim()?.takeIf { it.isNotEmpty() }?.take(60)
            val safeDesc = raw.contentDescription?.trim()?.takeIf { it.isNotEmpty() }?.take(60)

            // Skip unlabeled non-editable wrappers if they add zero signal
            if (safeText == null && safeDesc == null && !raw.isEditable && !raw.isScrollable) {
                continue
            }

            compactList.add(
                CompactUiNode(
                    id = nextId++,
                    cls = shortClass,
                    text = safeText,
                    desc = safeDesc,
                    act = actFlags,
                    bounds = listOf(raw.left, raw.top, raw.right, raw.bottom)
                )
            )
        }

        return CompactedUiSnapshot(
            nodes = compactList,
            json = json.encodeToString(compactList)
        )
    }
}
