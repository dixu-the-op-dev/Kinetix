package com.kinetix.app.ai

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

object AgentPromptBuilder {
    const val SYSTEM_PROMPT = """You are KINETIX, an autonomous Android voice UI agent.
Given a user goal, the current app package, a compact JSON list of visible UI nodes (each with an integer id), and recent actions, decide the SINGLE next action to execute.

Respond with ONLY a valid JSON object matching this exact schema:
{
  "thought": "brief reasoning",
  "action": "OPEN_APP | CLICK_NODE | TYPE_TEXT | SCROLL | PRESS_BACK | PRESS_HOME | WAIT | DONE | FAIL",
  "nodeId": 12,
  "text": "string if TYPE_TEXT or summary if DONE/FAIL",
  "packageName": "android package name if OPEN_APP",
  "direction": "UP or DOWN if SCROLL"
}

Rules:
- Use exact nodeId integers from the provided UI tree for CLICK_NODE and TYPE_TEXT.
- Never invent node IDs that do not exist.
- If the goal is already achieved, return DONE with a concise summary in "text".
- Keep thoughts short (under 15 words).
- If you cannot proceed after trying, return FAIL with a short explanation in "text"."""

    fun buildUserPrompt(req: PlannerRequest): String {
        val history = if (req.previousSteps.isEmpty()) "none"
        else req.previousSteps.joinToString("\n")
        return """Goal: ${req.userCommand}
Step: ${req.stepIndex}/${req.maxSteps}
Current Package: ${req.currentPackage}
Previous Steps:
$history
Launchable Apps (hint): ${req.installedAppsHint}
Visible UI Tree:
${req.uiTreeJson}"""
    }
}

object AgentJsonParser {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    /**
     * Extracts and sanitizes an AgentAction JSON object from raw model output
     * (handles optional markdown code fences cleanly).
     */
    fun parseActionJson(rawText: String): AgentAction {
        val trimmed = rawText.trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val start = trimmed.indexOf('{')
        val end = trimmed.lastIndexOf('}')
        val candidate = if (start >= 0 && end > start) trimmed.substring(start, end + 1) else trimmed
        return json.decodeFromString<AgentAction>(candidate).sanitized()
    }

    fun parseGeminiResponseBody(body: String): AgentAction {
        val root = json.parseToJsonElement(body).jsonObject
        val text = root["candidates"]
            ?.jsonArray?.firstOrNull()?.jsonObject
            ?.get("content")?.jsonObject
            ?.get("parts")?.jsonArray?.firstOrNull()?.jsonObject
            ?.get("text")?.jsonPrimitive?.content
            ?: throw IllegalStateException("Gemini response missing candidate text")
        return parseActionJson(text)
    }

    fun parseGroqResponseBody(body: String): AgentAction {
        val root = json.parseToJsonElement(body).jsonObject
        val text = root["choices"]
            ?.jsonArray?.firstOrNull()?.jsonObject
            ?.get("message")?.jsonObject
            ?.get("content")?.jsonPrimitive?.content
            ?: throw IllegalStateException("Groq response missing choice content")
        return parseActionJson(text)
    }
}

class GeminiPlannerClient(
    private val apiKey: String,
    private val model: String = "gemini-3.5-flash-lite",
    private val httpClient: OkHttpClient = defaultHttpClient()
) : AiPlannerClient {

    override suspend fun planNextAction(request: PlannerRequest): Result<AgentAction> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanedKey = apiKey.trim()
            require(cleanedKey.isNotBlank()) { "Gemini API key is missing. Add your AQ. key in Settings." }
            val payload = buildJsonObject {
                put("system_instruction", buildJsonObject {
                    put("parts", buildJsonArray {
                        add(buildJsonObject { put("text", AgentPromptBuilder.SYSTEM_PROMPT) })
                    })
                })
                put("contents", buildJsonArray {
                    add(buildJsonObject {
                        put("role", "user")
                        put("parts", buildJsonArray {
                            add(buildJsonObject { put("text", AgentPromptBuilder.buildUserPrompt(request)) })
                        })
                    })
                })
                put("generationConfig", buildJsonObject {
                    put("temperature", 0.2)
                    put("responseMimeType", "application/json")
                })
            }.toString()

            // Supports both new Google AI Studio AQ. auth keys and restricted AIza keys via header.
            val url = "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent"
            val httpRequest = Request.Builder()
                .url(url)
                .addHeader("x-goog-api-key", cleanedKey)
                .addHeader("Content-Type", "application/json")
                .post(payload.toRequestBody(JSON_MEDIA_TYPE))
                .build()

            httpClient.newCall(httpRequest).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    val hint = when {
                        resp.code == 404 -> " (Model '$model' unavailable — tap Sync in Settings)"
                        resp.code == 401 && cleanedKey.startsWith("AQ.") -> " (New AQ. keys can take ~1 min to activate)"
                        else -> ""
                    }
                    throw IllegalStateException("Gemini HTTP ${resp.code}$hint: ${body.take(160)}")
                }
                AgentJsonParser.parseGeminiResponseBody(body)
            }
        }
    }

    override suspend fun testConnection(): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanedKey = apiKey.trim()
            require(cleanedKey.isNotBlank()) { "Enter your Gemini API key (AQ.…) first." }
            val payload = buildJsonObject {
                put("contents", buildJsonArray {
                    add(buildJsonObject {
                        put("parts", buildJsonArray {
                            add(buildJsonObject { put("text", "Reply with JSON: {\"ok\":true}") })
                        })
                    })
                })
                put("generationConfig", buildJsonObject {
                    put("responseMimeType", "application/json")
                })
            }.toString()
            val url = "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent"
            val req = Request.Builder()
                .url(url)
                .addHeader("x-goog-api-key", cleanedKey)
                .addHeader("Content-Type", "application/json")
                .post(payload.toRequestBody(JSON_MEDIA_TYPE))
                .build()
            httpClient.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    val hint = when {
                        resp.code == 404 -> " — model '$model' not found; tap Sync to pick a live model"
                        resp.code == 401 && cleanedKey.startsWith("AQ.") -> " — new AQ. key may need ~1 min to activate"
                        else -> ""
                    }
                    val detail = body.replace(Regex("\\s+"), " ").take(120)
                    throw IllegalStateException("Gemini HTTP ${resp.code}$hint${if (detail.isNotEmpty()) "\n$detail" else ""}")
                }
                val keyType = if (cleanedKey.startsWith("AQ.")) "AQ. Auth Key" else "Standard Key"
                "Connected to Gemini ($model • $keyType)"
            }
        }
    }
}

class GroqPlannerClient(
    private val apiKey: String,
    private val model: String = "openai/gpt-oss-120b",
    private val httpClient: OkHttpClient = defaultHttpClient()
) : AiPlannerClient {

    override suspend fun planNextAction(request: PlannerRequest): Result<AgentAction> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanedKey = apiKey.trim()
            require(cleanedKey.isNotBlank()) { "Groq API key is missing. Add it in Settings." }
            val payload = buildJsonObject {
                put("model", model)
                put("temperature", 0.2)
                put("response_format", buildJsonObject { put("type", "json_object") })
                put("messages", buildJsonArray {
                    add(buildJsonObject {
                        put("role", "system")
                        put("content", AgentPromptBuilder.SYSTEM_PROMPT)
                    })
                    add(buildJsonObject {
                        put("role", "user")
                        put("content", AgentPromptBuilder.buildUserPrompt(request))
                    })
                })
            }.toString()

            val httpRequest = Request.Builder()
                .url("https://api.groq.com/openai/v1/chat/completions")
                .addHeader("Authorization", "Bearer $cleanedKey")
                .post(payload.toRequestBody(JSON_MEDIA_TYPE))
                .build()

            httpClient.newCall(httpRequest).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw IllegalStateException("Groq HTTP ${resp.code}: ${body.take(180)}")
                }
                AgentJsonParser.parseGroqResponseBody(body)
            }
        }
    }

    override suspend fun testConnection(): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanedKey = apiKey.trim()
            require(cleanedKey.isNotBlank()) { "Enter your Groq API key first." }
            val payload = buildJsonObject {
                put("model", model)
                put("response_format", buildJsonObject { put("type", "json_object") })
                put("messages", buildJsonArray {
                    add(buildJsonObject {
                        put("role", "user")
                        put("content", "Reply with JSON: {\"ok\":true}")
                    })
                })
            }.toString()
            val req = Request.Builder()
                .url("https://api.groq.com/openai/v1/chat/completions")
                .addHeader("Authorization", "Bearer $cleanedKey")
                .post(payload.toRequestBody(JSON_MEDIA_TYPE))
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw IllegalStateException("Groq error HTTP ${resp.code}")
                }
                "Connected to Groq ($model)"
            }
        }
    }
}

object GroqModelFetcher {
    private val json = Json { ignoreUnknownKeys = true }

    /**
     * Fetches live active chat/reasoning models directly from Groq Console API
     * (filtering out audio/whisper/tts/guard models).
     */
    suspend fun fetchLiveModels(apiKey: String): Result<List<String>> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanedKey = apiKey.trim()
            require(cleanedKey.isNotBlank()) { "Add your Groq API key to sync live models." }
            val req = Request.Builder()
                .url("https://api.groq.com/openai/v1/models")
                .addHeader("Authorization", "Bearer $cleanedKey")
                .get()
                .build()
            defaultHttpClient().newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw IllegalStateException("Groq models HTTP ${resp.code}")
                }
                val root = json.parseToJsonElement(body).jsonObject
                val ids = root["data"]?.jsonArray.orEmpty()
                    .mapNotNull { it.jsonObject["id"]?.jsonPrimitive?.content }
                    .filterNot { id ->
                        val lower = id.lowercase()
                        lower.contains("whisper") || lower.contains("tts") ||
                            lower.contains("playai") || lower.contains("guard") ||
                            lower.contains("safeguard") || lower.contains("compound")
                    }
                    .sorted()
                if (ids.isEmpty()) AiProvider.GROQ.models else ids
            }
        }
    }
}

object GeminiModelFetcher {
    private val json = Json { ignoreUnknownKeys = true }

    /**
     * Fetches live Gemini models supporting generateContent using the x-goog-api-key header
     * (compatible with both AQ. Auth Keys and restricted AIza keys).
     */
    suspend fun fetchLiveModels(apiKey: String): Result<List<String>> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanedKey = apiKey.trim()
            require(cleanedKey.isNotBlank()) { "Add your Gemini API key (AQ.…) to sync live models." }
            val req = Request.Builder()
                .url("https://generativelanguage.googleapis.com/v1beta/models?pageSize=100")
                .addHeader("x-goog-api-key", cleanedKey)
                .get()
                .build()
            defaultHttpClient().newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw IllegalStateException("Gemini models HTTP ${resp.code}: ${body.take(120)}")
                }
                val root = json.parseToJsonElement(body).jsonObject
                val ids = root["models"]?.jsonArray.orEmpty()
                    .mapNotNull { el ->
                        val obj = el.jsonObject
                        val methods = obj["supportedGenerationMethods"]?.jsonArray
                            ?.mapNotNull { it.jsonPrimitive.content }.orEmpty()
                        val name = obj["name"]?.jsonPrimitive?.content?.removePrefix("models/") ?: return@mapNotNull null
                        if (methods.contains("generateContent") && name.startsWith("gemini-")) name else null
                    }
                    .filterNot { id ->
                        val lower = id.lowercase()
                        lower.contains("embedding") || lower.contains("imagen") ||
                            lower.contains("veo") || lower.contains("tts") ||
                            lower.contains("lyria") || lower.contains("aqa") ||
                            lower.contains("2.5-") || lower.contains("2.0-") ||
                            lower.contains("1.5-") || lower.contains("4-argon")
                    }
                    .distinct()
                    .sortedDescending()
                if (ids.isEmpty()) AiProvider.GEMINI.models else ids
            }
        }
    }
}

object AiClientFactory {
    fun create(provider: AiProvider, apiKey: String, model: String): AiPlannerClient {
        return when (provider) {
            AiProvider.GEMINI -> GeminiPlannerClient(apiKey = apiKey, model = model)
            AiProvider.GROQ -> GroqPlannerClient(apiKey = apiKey, model = model)
        }
    }
}

private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

private fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
    .connectTimeout(15, TimeUnit.SECONDS)
    .readTimeout(30, TimeUnit.SECONDS)
    .writeTimeout(15, TimeUnit.SECONDS)
    .build()
