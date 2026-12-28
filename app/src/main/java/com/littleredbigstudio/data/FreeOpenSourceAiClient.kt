package com.littleredbigstudio.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

data class FreeAiMessage(
    val role: String, // "system", "user", "assistant"
    val content: String,
)

data class FreeAiReply(
    val text: String,
    val modelLabel: String,
    val provider: String,
)

/**
 * Zero-API-key open-source AI fallback client using verified live community endpoints:
 *  1. Pollinations OpenAI-compatible anonymous endpoint (`openai-fast` / Nemotron 3.5 Lightning / GPT-OSS)
 *  2. Mlvoca Ollama open-weights endpoint (`deepseek-r1:1.5b` -> `tinyllama`)
 *  3. Pollinations Image endpoint (`image.pollinations.ai`) for album art & video scene plates
 *
 * Security safeguard: Automatically strips private owner perspective blocks before sending
 * prompts to any public community fallback endpoint.
 */
class FreeOpenSourceAiClient {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }
    private val jsonMedia = "application/json; charset=utf-8".toMediaType()
    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(28, TimeUnit.SECONDS)
        .build()

    // Tracks anonymous rate-limit cooldown for Pollinations (HTTP 402 free-limit window)
    private val pollinationsCooldownUntilMs = AtomicLong(0L)

    suspend fun generateReply(
        systemPrompt: String,
        history: List<FreeAiMessage> = emptyList(),
        userPrompt: String,
        jsonMode: Boolean = false,
    ): FreeAiReply = withContext(Dispatchers.IO) {
        val safeSystem = sanitizePublicSystemPrompt(systemPrompt)
        val errors = mutableListOf<String>()

        // Tier A: Pollinations OpenAI-compatible open-weight pool (openai-fast: Nemotron 3.5 Lightning / GPT-OSS)
        val now = System.currentTimeMillis()
        if (now >= pollinationsCooldownUntilMs.get()) {
            try {
                val reply = callPollinationsOpenAi(
                    systemPrompt = safeSystem,
                    history = history,
                    userPrompt = userPrompt,
                    jsonMode = jsonMode,
                )
                return@withContext reply
            } catch (e: Exception) {
                val msg = e.message.orEmpty()
                if (msg.contains("402") || msg.contains("FREE_LIMIT", ignoreCase = true)) {
                    pollinationsCooldownUntilMs.set(System.currentTimeMillis() + 46_000L)
                }
                errors.add("pollinations: ${msg.take(120)}")
            }
        } else {
            errors.add("pollinations: cooldown active")
        }

        // Tier B: Mlvoca open-weights Ollama — DeepSeek-R1 1.5B (strong reasoning, zero key, no 45s cap)
        try {
            return@withContext callMlvocaOllama(
                model = "deepseek-r1:1.5b",
                systemPrompt = safeSystem,
                history = history,
                userPrompt = userPrompt,
                jsonMode = jsonMode,
            )
        } catch (e: Exception) {
            errors.add("deepseek-r1: ${e.message.orEmpty().take(120)}")
        }

        // Tier C: Mlvoca open-weights Ollama — TinyLlama (ultra-fast guaranteed backup)
        try {
            return@withContext callMlvocaOllama(
                model = "tinyllama",
                systemPrompt = safeSystem,
                history = history,
                userPrompt = userPrompt,
                jsonMode = jsonMode,
            )
        } catch (e: Exception) {
            errors.add("tinyllama: ${e.message.orEmpty().take(120)}")
        }

        throw IllegalStateException("All free open-source AI fallbacks unavailable (${errors.joinToString("; ")})")
    }

    /** Generates a real JPEG image using the free zero-key Pollinations image service. */
    suspend fun generateImageBytes(
        prompt: String,
        width: Int = 1024,
        height: Int = 1024,
    ): ByteArray = withContext(Dispatchers.IO) {
        val cleanPrompt = prompt
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(520)
            .ifBlank { "Dramatic obsidian black and ruby crimson vinyl album cover art, glossy studio lighting, no text" }
        val encoded = URLEncoder.encode(cleanPrompt, "UTF-8")
        val seed = (System.currentTimeMillis() % 100_000L).toInt()
        val url = "https://image.pollinations.ai/prompt/$encoded?width=$width&height=$height&nologo=true&seed=$seed"
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "LittleRedsBigStudio/1.0 (Android)")
            .get()
            .build()

        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IllegalStateException("Free image fallback HTTP ${resp.code}")
            }
            val bytes = resp.body?.bytes()
            if (bytes == null || bytes.size < 1024) {
                throw IllegalStateException("Free image fallback returned empty bytes")
            }
            bytes
        }
    }

    private fun callPollinationsOpenAi(
        systemPrompt: String,
        history: List<FreeAiMessage>,
        userPrompt: String,
        jsonMode: Boolean,
    ): FreeAiReply {
        val effectiveSystem = if (jsonMode) {
            "$systemPrompt\nReturn ONLY a single valid JSON object with no markdown code fences and no extra commentary."
        } else {
            systemPrompt
        }

        val payload = buildJsonObject {
            put("model", "openai-fast")
            put("messages", buildJsonArray {
                if (effectiveSystem.isNotBlank()) {
                    addJsonObject {
                        put("role", "system")
                        put("content", effectiveSystem)
                    }
                }
                history.takeLast(8).forEach { msg ->
                    addJsonObject {
                        put("role", if (msg.role == "user") "user" else "assistant")
                        put("content", msg.content.take(900))
                    }
                }
                addJsonObject {
                    put("role", "user")
                    put("content", userPrompt)
                }
            })
        }.toString()

        val req = Request.Builder()
            .url(POLLINATIONS_CHAT_URL)
            .header("User-Agent", "LittleRedsBigStudio/1.0 (Android)")
            .post(payload.toRequestBody(jsonMedia))
            .build()

        client.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException("HTTP ${resp.code}: ${body.take(180)}")
            }
            val root = json.parseToJsonElement(body).jsonObject
            val actualModel = root["model"]?.jsonPrimitive?.contentOrNull
                ?.substringAfterLast('/')
                ?.takeIf { it.isNotBlank() }
                ?: "openai-fast"
            val choices = root["choices"]?.jsonArray
            val rawContent = choices?.firstOrNull()?.jsonObject
                ?.get("message")?.jsonObject
                ?.get("content")?.jsonPrimitive?.contentOrNull
                .orEmpty()
            val cleaned = stripReasoningTags(rawContent)
            if (cleaned.isBlank()) {
                throw IllegalStateException("Empty reply from Pollinations")
            }
            return FreeAiReply(
                text = cleaned,
                modelLabel = "$actualModel (free fallback)",
                provider = "pollinations",
            )
        }
    }

    private fun callMlvocaOllama(
        model: String,
        systemPrompt: String,
        history: List<FreeAiMessage>,
        userPrompt: String,
        jsonMode: Boolean,
    ): FreeAiReply {
        val conversationPrompt = buildString {
            if (history.isNotEmpty()) {
                history.takeLast(4).forEach { msg ->
                    val speaker = if (msg.role == "user") "User" else "Buddy"
                    appendLine("$speaker: ${msg.content.take(350)}")
                }
                appendLine()
            }
            append(userPrompt)
            if (jsonMode) {
                appendLine()
                appendLine("Respond ONLY with a single valid JSON object. No markdown fences, no commentary.")
            }
        }.trim()

        val payload = buildJsonObject {
            put("model", model)
            if (systemPrompt.isNotBlank()) put("system", systemPrompt.take(1400))
            put("prompt", conversationPrompt)
            put("stream", false)
        }.toString()

        val req = Request.Builder()
            .url(MLVOCA_GENERATE_URL)
            .header("User-Agent", "LittleRedsBigStudio/1.0 (Android)")
            .post(payload.toRequestBody(jsonMedia))
            .build()

        client.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException("HTTP ${resp.code}: ${body.take(160)}")
            }
            val root = json.parseToJsonElement(body).jsonObject
            val err = root["error"]?.jsonPrimitive?.contentOrNull
            if (!err.isNullOrBlank()) {
                throw IllegalStateException(err)
            }
            val rawResponse = root["response"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val cleaned = stripReasoningTags(rawResponse)
            if (cleaned.isBlank()) {
                throw IllegalStateException("Empty reply from $model")
            }
            return FreeAiReply(
                text = cleaned,
                modelLabel = "$model (open-source fallback)",
                provider = "mlvoca",
            )
        }
    }

    companion object {
        const val POLLINATIONS_CHAT_URL = "https://text.pollinations.ai/openai"
        const val MLVOCA_GENERATE_URL = "https://mlvoca.com/api/generate"

        /**
         * Strips private owner worldview notes before transmitting prompts to public
         * free community fallback endpoints. Keeps Buddy's public persona and music context.
         */
        fun sanitizePublicSystemPrompt(systemPrompt: String): String {
            val idx = systemPrompt.indexOf("Private perspective reference")
            val trimmed = if (idx >= 0) systemPrompt.substring(0, idx) else systemPrompt
            return trimmed
                .trim()
                .ifBlank {
                    "You are Buddy, the warm, honest, creative AI music studio companion inside Little Red's Big Studio. Help the creator with songwriting, lyrics, production, mixing, video ideas, and music questions clearly and encouragingly."
                }
        }

        /** Removes <think>...</think> reasoning tags emitted by open-source reasoning models. */
        fun stripReasoningTags(raw: String): String = raw
            .replace(Regex("<think>[\\s\\S]*?</think>", RegexOption.IGNORE_CASE), "")
            .trim()

        /** Safely extracts the first complete JSON object `{...}` from a text completion. */
        fun extractJsonObject(raw: String): String? {
            val cleaned = stripReasoningTags(raw)
                .replace(Regex("```(?:json)?", RegexOption.IGNORE_CASE), "")
                .replace("```", "")
                .trim()
            val start = cleaned.indexOf('{')
            val end = cleaned.lastIndexOf('}')
            if (start < 0 || end <= start) return null
            return cleaned.substring(start, end + 1)
        }
    }
}
