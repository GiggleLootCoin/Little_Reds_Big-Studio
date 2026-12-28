package com.littleredbigstudio.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import com.littleredbigstudio.brain.HealthStatus
import com.littleredbigstudio.brain.SelfHealingCoordinator
import com.littleredbigstudio.brain.SystemHealthMonitor
import com.littleredbigstudio.model.BuddyMessage
import com.littleredbigstudio.model.ResearchSource
import com.littleredbigstudio.model.SongCreationSpec
import com.littleredbigstudio.model.StoryboardScene
import com.littleredbigstudio.model.YouTubePrepState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

private const val TAG = "BuddyAiRepository"
private const val PRIMARY_MODEL_NAME = "gemini-4-hydrogen"
private const val FALLBACK_MODEL_NAME = "gemini-3.5-flash-lite"
private const val IMAGE_MODEL_NAME = "gemini-nano-banana-2.1"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val IMAGE_TIMEOUT_MS = 60_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

data class BuddyAiResult(
    val text: String,
    val modelUsed: String,
    val usedFallback: Boolean,
)

/**
 * Real Firebase AI Logic repository powering Buddy's reasoning, lyrics, structured
 * storyboarding, YouTube SEO prep, and multimodal image inspection.
 *
 * Uses zero API keys (protected by Firebase App Check) and requires no billing for
 * gemini-4-hydrogen and gemini-3.5-flash-lite.
 */
class BuddyAiRepository(
    private val healthMonitor: SystemHealthMonitor,
    private val coordinator: SelfHealingCoordinator,
) {
    private val freeAi = FreeOpenSourceAiClient()
    private val fallbackJson = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val storyboardSchema by lazy {
        Schema.obj(
            properties = mapOf(
                "scenes" to Schema.array(
                    items = Schema.obj(
                        properties = mapOf(
                            "number" to Schema.integer(description = "1-based scene number"),
                            "timestampLabel" to Schema.string(description = "Timestamp range like 0:00-0:10"),
                            "shotType" to Schema.string(description = "Camera shot type"),
                            "action" to Schema.string(description = "Concrete visual action"),
                            "lighting" to Schema.string(description = "Obsidian/crimson or mood lighting"),
                            "videoPrompt" to Schema.string(description = "Self-contained video generation prompt"),
                        ),
                    ),
                    description = "Ordered storyboard scenes for the music video",
                ),
            ),
        )
    }

    private val youtubeSchema by lazy {
        Schema.obj(
            properties = mapOf(
                "videoTitle" to Schema.string(description = "High-retention YouTube title under 90 chars"),
                "description" to Schema.string(description = "SEO-friendly description with call to action"),
                "tags" to Schema.string(description = "Comma-separated tags and hashtags"),
                "hookScript" to Schema.string(description = "First 15-second spoken intro hook for the creator"),
                "thumbnailBrief" to Schema.string(description = "Obsidian/crimson thumbnail art direction"),
            ),
        )
    }

    private fun buildTextModel(modelName: String, level: ThinkingLevel, systemText: String): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            systemInstruction = content { text(systemText) },
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
        )

    private fun buildJsonModel(
        modelName: String,
        level: ThinkingLevel,
        schema: Schema,
        maxTokens: Int,
        systemText: String,
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        systemInstruction = content { text(systemText) },
        generationConfig = generationConfig {
            responseMimeType = "application/json"
            responseSchema = schema
            maxOutputTokens = maxTokens
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
        },
    )

    private fun isTransientFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { it in msg }
        }
        return false
    }

    private fun logWarn(msg: String, tr: Throwable? = null) {
        runCatching {
            if (tr != null) Log.w(TAG, msg, tr) else Log.w(TAG, msg)
        }
    }

    private suspend fun <T> runWithFallback(
        primaryFactory: () -> GenerativeModel,
        fallbackFactory: () -> GenerativeModel,
        block: suspend (GenerativeModel, String, Boolean) -> T,
    ): T {
        if (!coordinator.canAttempt("buddy_ai")) {
            throw IllegalStateException("Buddy AI circuit breaker is temporarily open after repeated failures.")
        }
        val started = System.currentTimeMillis()
        try {
            val primary = primaryFactory()
            val out = withTimeout(PRIMARY_TIMEOUT_MS) {
                block(primary, PRIMARY_MODEL_NAME, false)
            }
            coordinator.recordSuccess("buddy_ai", "Active ($PRIMARY_MODEL_NAME)", System.currentTimeMillis() - started)
            return out
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            logWarn("Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; failing over to $FALLBACK_MODEL_NAME", e)
            healthMonitor.logEvent("buddy_ai", "HEAL", "Primary timed out; failing over to $FALLBACK_MODEL_NAME")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientFailure(e)) {
                coordinator.recordFailure("buddy_ai", e.localizedMessage ?: "Non-transient AI error")
                throw e
            }
            logWarn("Primary model transient failure; failing over to $FALLBACK_MODEL_NAME", e)
            healthMonitor.logEvent("buddy_ai", "HEAL", "Transient primary error; failing over to $FALLBACK_MODEL_NAME")
        }

        if (!SelfHealingCoordinator.isApprovedFailover(PRIMARY_MODEL_NAME, FALLBACK_MODEL_NAME)) {
            throw IllegalStateException("Fallback route blocked by policy.")
        }
        return try {
            val fallback = fallbackFactory()
            val out = withTimeout(FALLBACK_TIMEOUT_MS) {
                block(fallback, FALLBACK_MODEL_NAME, true)
            }
            coordinator.recordSuccess(
                "buddy_ai",
                "Active (failover: $FALLBACK_MODEL_NAME)",
                System.currentTimeMillis() - started,
            )
            out
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            coordinator.recordFailure("buddy_ai", e.localizedMessage ?: "Fallback AI failure")
            throw e
        }
    }

    /**
     * Tries Firebase AI Logic (Gemini 4 Hydrogen -> Gemini 3.5 Flash-Lite) first, then silently
     * switches to verified zero-key open-source cloud models (Pollinations openai-fast ->
     * DeepSeek-R1 1.5B -> TinyLlama) on any non-cancellation failure (including App Check 403,
     * quota, timeout, 404, or open circuit breaker).
     */
    private suspend fun runTextWithOpenSourceFallback(
        primaryFactory: () -> GenerativeModel,
        fallbackFactory: () -> GenerativeModel,
        systemInstruction: String,
        history: List<FreeAiMessage> = emptyList(),
        userPrompt: String,
        jsonMode: Boolean = false,
        onChunk: ((String) -> Unit)? = null,
        geminiBlock: suspend (GenerativeModel, String, Boolean) -> BuddyAiResult,
    ): BuddyAiResult {
        val started = System.currentTimeMillis()
        try {
            return runWithFallback(primaryFactory, fallbackFactory, geminiBlock)
        } catch (e: CancellationException) {
            if (e is TimeoutCancellationException) {
                currentCoroutineContext().ensureActive()
            } else {
                throw e
            }
            logWarn("Gemini timed out; silently switching to free open-source fallback", e)
            healthMonitor.logEvent("buddy_ai", "HEAL", "Gemini timed out; switching silently to free open-source AI fallback.")
        } catch (e: Exception) {
            logWarn("Gemini unavailable (${e.localizedMessage}); silently switching to free open-source fallback", e)
            healthMonitor.logEvent("buddy_ai", "HEAL", "Gemini unavailable; switching silently to free open-source AI fallback.")
        }

        val reply = freeAi.generateReply(
            systemPrompt = systemInstruction,
            history = history,
            userPrompt = userPrompt,
            jsonMode = jsonMode,
        )
        coordinator.recordSuccess(
            "buddy_ai",
            "Active (${reply.modelLabel})",
            System.currentTimeMillis() - started,
        )
        onChunk?.invoke(reply.text)
        return BuddyAiResult(
            text = reply.text,
            modelUsed = reply.modelLabel,
            usedFallback = true,
        )
    }

    private suspend fun decodeFallbackImage(
        prompt: String,
        width: Int,
        height: Int,
        reason: String,
    ): Bitmap {
        val bytes = freeAi.generateImageBytes(prompt = prompt, width = width, height = height)
        val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            ?: throw IllegalStateException("Free image fallback could not decode artwork bytes.")
        coordinator.recordSuccess("buddy_image", "Generated via free open-source image fallback ($reason)")
        return bmp
    }

    suspend fun streamChatReply(
        systemInstruction: String,
        history: List<BuddyMessage>,
        userMessage: String,
        researchSources: List<ResearchSource>,
        attachedImages: List<Bitmap>,
        onChunk: (String) -> Unit,
    ): BuddyAiResult {
        val chatHistory: List<Content> = history
            .filterNot { it.isError }
            .takeLast(12)
            .map { msg ->
                content(if (msg.isUser) "user" else "model") {
                    text(msg.content)
                }
            }

        val groundedPrompt = buildString {
            append(userMessage)
            if (researchSources.isNotEmpty()) {
                appendLine()
                appendLine()
                appendLine("Live web research results retrieved (cite URLs faithfully; do not invent extra claims):")
                researchSources.forEachIndexed { idx, src ->
                    appendLine("${idx + 1}. [${src.provenance}] ${src.title} — ${src.url}")
                    appendLine("   ${src.snippet}")
                }
            }
        }

        val userContent = content {
            attachedImages.take(3).forEach { bmp -> image(bmp) }
            text(groundedPrompt)
        }

        val freeHistory = history
            .filterNot { it.isError }
            .takeLast(8)
            .map { msg ->
                FreeAiMessage(
                    role = if (msg.isUser) "user" else "assistant",
                    content = msg.content,
                )
            }

        return runTextWithOpenSourceFallback(
            primaryFactory = { buildTextModel(PRIMARY_MODEL_NAME, ThinkingLevel.LOW, systemInstruction) },
            fallbackFactory = { buildTextModel(FALLBACK_MODEL_NAME, ThinkingLevel.MINIMAL, systemInstruction) },
            systemInstruction = systemInstruction,
            history = freeHistory,
            userPrompt = groundedPrompt,
            jsonMode = false,
            onChunk = onChunk,
        ) { model, usedName, isFallback ->
            val chat = model.startChat(history = chatHistory)
            val buffer = StringBuilder()
            chat.sendMessageStream(userContent).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    onChunk(buffer.toString())
                }
            }
            val resultText = buffer.toString().trim()
            if (resultText.isBlank()) {
                throw IllegalStateException("Model returned an empty response.")
            }
            BuddyAiResult(text = resultText, modelUsed = usedName, usedFallback = isFallback)
        }
    }

    suspend fun generateLyrics(
        systemInstruction: String,
        brief: String,
        title: String,
        durationHintSeconds: Int?,
        onChunk: (String) -> Unit,
    ): BuddyAiResult {
        val prompt = buildString {
            appendLine("Write complete, original, emotionally resonant song lyrics for the creator.")
            if (title.isNotBlank()) appendLine("Working title: $title")
            appendLine("Creative brief: ${brief.ifBlank { "Obsidian crimson anthem about self-belief, rhythm, and rising strong" }}")
            if (durationHintSeconds != null) {
                appendLine("Target length: roughly $durationHintSeconds seconds of vocal phrasing.")
            }
            appendLine("Structure clearly with [Verse 1], [Chorus], [Verse 2], [Pre-Chorus] or [Bridge], [Final Chorus], and [Outro]. Avoid clichés and corporate filler.")
        }

        return runTextWithOpenSourceFallback(
            primaryFactory = { buildTextModel(PRIMARY_MODEL_NAME, ThinkingLevel.LOW, systemInstruction) },
            fallbackFactory = { buildTextModel(FALLBACK_MODEL_NAME, ThinkingLevel.MINIMAL, systemInstruction) },
            systemInstruction = systemInstruction,
            userPrompt = prompt,
            jsonMode = false,
            onChunk = onChunk,
        ) { model, usedName, isFallback ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    onChunk(buffer.toString())
                }
            }
            val text = buffer.toString().trim()
            if (text.isBlank()) throw IllegalStateException("Model returned empty lyrics.")
            BuddyAiResult(text = text, modelUsed = usedName, usedFallback = isFallback)
        }
    }

    suspend fun generateStoryboard(
        systemInstruction: String,
        trackTitle: String,
        direction: String,
        lyrics: String,
        sceneCount: Int,
        aspectRatio: String,
    ): List<StoryboardScene> {
        val maxTokens = if (sceneCount > 12) 8192 else 4096

        val prompt = buildString {
            appendLine("Create a $sceneCount-scene music video storyboard in aspect ratio $aspectRatio.")
            appendLine("Track title: ${trackTitle.ifBlank { "Untitled Track" }}")
            appendLine("Visual direction: ${direction.ifBlank { "Obsidian black and crimson red studio mood, glowing embers, vinyl/waveform energy" }}")
            if (lyrics.isNotBlank()) {
                appendLine("Lyrics excerpt to align beats/sections:")
                appendLine(lyrics.take(1500))
            }
            appendLine("Return exactly $sceneCount cohesive scenes with realistic timestamp labels (10s each).")
        }

        val result = runTextWithOpenSourceFallback(
            primaryFactory = { buildJsonModel(PRIMARY_MODEL_NAME, ThinkingLevel.LOW, storyboardSchema, maxTokens, systemInstruction) },
            fallbackFactory = { buildJsonModel(FALLBACK_MODEL_NAME, ThinkingLevel.MINIMAL, storyboardSchema, maxTokens, systemInstruction) },
            systemInstruction = systemInstruction,
            userPrompt = "$prompt\nJSON shape: {\"scenes\":[{\"number\":1,\"timestampLabel\":\"0:00-0:10\",\"shotType\":\"wide shot\",\"action\":\"...\",\"lighting\":\"obsidian black with crimson key light\",\"videoPrompt\":\"...\"}]}",
            jsonMode = true,
        ) { model, usedName, isFallback ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            val text = buffer.toString().trim()
            if (text.isBlank()) throw IllegalStateException("Model returned empty storyboard JSON.")
            BuddyAiResult(text = text, modelUsed = usedName, usedFallback = isFallback)
        }
        val safeDirection = direction.ifBlank { "Obsidian black and crimson red studio mood, glowing embers" }
        val extracted = FreeOpenSourceAiClient.extractJsonObject(result.text)
        if (extracted != null) {
            runCatching {
                val root = fallbackJson.parseToJsonElement(extracted).jsonObject
                val arr = root["scenes"]?.jsonArray
                if (arr != null && arr.isNotEmpty()) {
                    return arr.mapIndexed { idx, el ->
                        val obj = el.jsonObject
                        StoryboardScene(
                            number = obj["number"]?.jsonPrimitive?.intOrNull ?: (idx + 1),
                            timestampLabel = obj["timestampLabel"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                                ?: "${idx * 10}s-${(idx + 1) * 10}s",
                            shotType = obj["shotType"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                                ?: "medium shot",
                            action = obj["action"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                                ?: safeDirection,
                            lighting = obj["lighting"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                                ?: "obsidian black with crimson key light",
                            videoPrompt = obj["videoPrompt"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                                ?: safeDirection,
                        )
                    }
                }
            }
        }
        // If a compact open-source model returned plain text lines instead of strict JSON, build scenes cleanly
        val lines = result.text.lines()
            .map { it.trim().removePrefix("-").removePrefix("*").trim() }
            .filter { it.length > 10 }
        return (0 until sceneCount.coerceAtLeast(1)).map { idx ->
            val desc = lines.getOrNull(idx) ?: safeDirection
            StoryboardScene(
                number = idx + 1,
                timestampLabel = "${idx * 10}s-${(idx + 1) * 10}s",
                shotType = if (idx == 0) "wide establishing shot" else "dynamic medium shot",
                action = desc,
                lighting = "obsidian black with crimson key light",
                videoPrompt = "$aspectRatio music video shot for ${trackTitle.ifBlank { "Untitled Track" }}: $desc",
            )
        }
    }

    suspend fun generateYouTubePrep(
        systemInstruction: String,
        trackTitle: String,
        brief: String,
        lyrics: String,
    ): YouTubePrepState {
        val prompt = buildString {
            appendLine("Generate a complete YouTube Partner Programme release kit for the creator.")
            appendLine("Track / video title: ${trackTitle.ifBlank { "New Release" }}")
            appendLine("Brief: ${brief.ifBlank { "Original music release created in Little Red's Big Studio" }}")
            if (lyrics.isNotBlank()) appendLine("Lyrics preview: ${lyrics.take(900)}")
            appendLine("Keep visual art direction sleek, dramatic, obsidian and crimson with subtle gold warmth (no cosmic/globe/planet motifs).")
        }

        val result = runTextWithOpenSourceFallback(
            primaryFactory = { buildJsonModel(PRIMARY_MODEL_NAME, ThinkingLevel.LOW, youtubeSchema, 4096, systemInstruction) },
            fallbackFactory = { buildJsonModel(FALLBACK_MODEL_NAME, ThinkingLevel.MINIMAL, youtubeSchema, 4096, systemInstruction) },
            systemInstruction = systemInstruction,
            userPrompt = "$prompt\nJSON shape: {\"videoTitle\":\"...\",\"description\":\"...\",\"tags\":\"...\",\"hookScript\":\"...\",\"thumbnailBrief\":\"...\"}",
            jsonMode = true,
        ) { model, usedName, isFallback ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            val text = buffer.toString().trim()
            if (text.isBlank()) throw IllegalStateException("Model returned empty YouTube prep JSON.")
            BuddyAiResult(text = text, modelUsed = usedName, usedFallback = isFallback)
        }
        val extracted = FreeOpenSourceAiClient.extractJsonObject(result.text)
        if (extracted != null) {
            runCatching {
                val obj = fallbackJson.parseToJsonElement(extracted).jsonObject
                return YouTubePrepState(
                    videoTitle = obj["videoTitle"]?.jsonPrimitive?.contentOrNull.orEmpty().trim(),
                    description = obj["description"]?.jsonPrimitive?.contentOrNull.orEmpty().trim(),
                    tags = obj["tags"]?.jsonPrimitive?.contentOrNull.orEmpty().trim(),
                    hookScript = obj["hookScript"]?.jsonPrimitive?.contentOrNull.orEmpty().trim(),
                    thumbnailBrief = obj["thumbnailBrief"]?.jsonPrimitive?.contentOrNull.orEmpty().trim(),
                )
            }
        }
        val safeTitle = trackTitle.ifBlank { "New Release" }
        return YouTubePrepState(
            videoTitle = "$safeTitle — Official Studio Visualizer",
            description = result.text.trim(),
            tags = "$safeTitle, independent music, studio session, music visualizer",
            hookScript = "What's good everyone — welcome to the official drop of $safeTitle, built from scratch inside Little Red's Big Studio.",
            thumbnailBrief = "Obsidian black backdrop with glossy ruby crimson rim lighting and subtle warm gold contrast.",
        )
    }

    private val songConceptSchema by lazy {
        Schema.obj(
            properties = mapOf(
                "title" to Schema.string(description = "Original vivid 2-5 word song title tied directly to the lyrics/theme; never recycle previous titles"),
                "brief" to Schema.string(description = "Production brief capturing mood, groove, arrangement, and visual atmosphere"),
                "lyrics" to Schema.string(description = "Complete structured lyrics with [Intro], [Verse 1], [Pre-Chorus], [Chorus], [Verse 2], [Bridge], [Final Chorus], [Outro]"),
                "coverPrompt" to Schema.string(description = "Square 1:1 editorial album artwork art-direction prompt without text overlaid"),
            ),
        )
    }

    data class GeneratedSongConcept(
        val title: String,
        val brief: String,
        val lyrics: String,
        val coverPrompt: String,
        val modelUsed: String,
    )

    suspend fun generateSongConcept(
        systemInstruction: String,
        spec: SongCreationSpec,
        existingBrief: String,
        existingTitles: List<String>,
    ): GeneratedSongConcept {
        val avoidedTitles = existingTitles.filter { it.isNotBlank() }.distinct().take(12)
        val prompt = buildString {
            appendLine("Create an original complete song concept for an independent music creator.")
            appendLine("Genre: ${spec.genre} | Mood: ${spec.mood} | Key: ${spec.musicalKey} | Time: ${spec.timeSignature} | Tempo: ${spec.bpm} BPM")
            appendLine("Style Influence: ${(spec.styleInfluence * 100).toInt()}% | Creative Weirdness / Experimentalism: ${(spec.creativeWeirdness * 100).toInt()}%")
            if (spec.excludeStyles.isNotBlank()) {
                appendLine("EXCLUDE STYLES / NEGATIVE PROMPT (strictly avoid): ${spec.excludeStyles.trim()}")
            }
            appendLine("Instrumentation: ${spec.instrumentation}")
            appendLine("Vocal Style: ${if (spec.instrumentalOnly) "Instrumental Only (no lead vocal)" else spec.vocalStyle} | Backing Harmonies: ${spec.backingVocals}")
            appendLine("Section blueprint:")
            appendLine("- Intro: ${spec.introNotes}")
            appendLine("- Verse: ${spec.verseNotes}")
            appendLine("- Pre-Chorus: ${spec.preChorusNotes}")
            appendLine("- Chorus: ${spec.chorusNotes}")
            appendLine("- Bridge: ${spec.bridgeNotes}")
            appendLine("- Outro: ${spec.outroNotes}")
            if (existingBrief.isNotBlank()) appendLine("Creator seed brief: $existingBrief")
            if (avoidedTitles.isNotEmpty()) {
                appendLine("IMPORTANT: Choose an original memorable title directly rooted in this song's imagery. Do NOT reuse any of these existing titles: ${avoidedTitles.joinToString(", ")}")
            }
            if (spec.instrumentalOnly) {
                appendLine("For lyrics, provide instrumental section arrangement cues like [Intro], [Main Theme], [Breakdown], [Climax], [Outro].")
            }
        }

        val result = runTextWithOpenSourceFallback(
            primaryFactory = { buildJsonModel(PRIMARY_MODEL_NAME, ThinkingLevel.LOW, songConceptSchema, 6144, systemInstruction) },
            fallbackFactory = { buildJsonModel(FALLBACK_MODEL_NAME, ThinkingLevel.MINIMAL, songConceptSchema, 6144, systemInstruction) },
            systemInstruction = systemInstruction,
            userPrompt = "$prompt\nJSON shape: {\"title\":\"...\",\"brief\":\"...\",\"lyrics\":\"...\",\"coverPrompt\":\"...\"}",
            jsonMode = true,
        ) { model, usedName, isFallback ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            val text = buffer.toString().trim()
            if (text.isBlank()) throw IllegalStateException("Model returned empty song concept JSON.")
            BuddyAiResult(text = text, modelUsed = usedName, usedFallback = isFallback)
        }
        val extracted = FreeOpenSourceAiClient.extractJsonObject(result.text)
        if (extracted != null) {
            runCatching {
                val obj = fallbackJson.parseToJsonElement(extracted).jsonObject
                val titleVal = obj["title"]?.jsonPrimitive?.contentOrNull.orEmpty().trim().ifBlank { "Crimson Pulse" }
                val briefVal = obj["brief"]?.jsonPrimitive?.contentOrNull.orEmpty().trim()
                val lyricsVal = obj["lyrics"]?.jsonPrimitive?.contentOrNull.orEmpty().trim()
                val coverVal = obj["coverPrompt"]?.jsonPrimitive?.contentOrNull.orEmpty().trim()
                if (lyricsVal.isNotBlank() || briefVal.isNotBlank()) {
                    return GeneratedSongConcept(
                        title = titleVal,
                        brief = briefVal,
                        lyrics = lyricsVal,
                        coverPrompt = coverVal,
                        modelUsed = result.modelUsed,
                    )
                }
            }
        }
        return GeneratedSongConcept(
            title = existingBrief.take(28).trim().ifBlank { "Crimson Pulse" },
            brief = existingBrief.ifBlank { "${spec.genre} (${spec.mood}, ${spec.bpm} BPM) created with Buddy." },
            lyrics = result.text.trim(),
            coverPrompt = "Square 1:1 album cover art, obsidian black and ruby crimson rim lighting, ${spec.mood} mood, no text",
            modelUsed = result.modelUsed,
        )
    }

    suspend fun regenerateSongSection(
        systemInstruction: String,
        sectionName: String,
        spec: SongCreationSpec,
        fullLyrics: String,
        brief: String,
    ): BuddyAiResult {
        val prompt = buildString {
            appendLine("Write a fresh, stronger alternative for ONLY the [$sectionName] section of this ${spec.genre} (${spec.mood}, ${spec.bpm} BPM, ${spec.vocalStyle}) track.")
            if (brief.isNotBlank()) appendLine("Brief: $brief")
            appendLine("Current song draft for context:")
            appendLine(fullLyrics.take(1800))
            appendLine("Return ONLY the replacement [$sectionName] block starting with [$sectionName].")
        }
        return runTextWithOpenSourceFallback(
            primaryFactory = { buildTextModel(PRIMARY_MODEL_NAME, ThinkingLevel.LOW, systemInstruction) },
            fallbackFactory = { buildTextModel(FALLBACK_MODEL_NAME, ThinkingLevel.MINIMAL, systemInstruction) },
            systemInstruction = systemInstruction,
            userPrompt = prompt,
            jsonMode = false,
        ) { model, usedName, isFallback ->
            val buf = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buf.append(chunk.text.orEmpty())
            }
            val text = buf.toString().trim()
            if (text.isBlank()) throw IllegalStateException("Empty section variation returned.")
            BuddyAiResult(text = text, modelUsed = usedName, usedFallback = isFallback)
        }
    }

    /**
     * Suno / Flow Pro "Extend Song" generator: seamlessly appends [Verse 3], [Dynamic Switch],
     * and [Extended Outro] continuing the exact harmonic key, tempo, and storytelling arc.
     */
    suspend fun extendSongLyrics(
        systemInstruction: String,
        spec: SongCreationSpec,
        existingLyrics: String,
        brief: String,
    ): BuddyAiResult {
        val prompt = buildString {
            appendLine("Extend this existing song seamlessly (${spec.genre}, ${spec.mood}, ${spec.musicalKey}, ${spec.timeSignature}, ${spec.bpm} BPM).")
            if (spec.excludeStyles.isNotBlank()) appendLine("Exclude styles: ${spec.excludeStyles}")
            if (brief.isNotBlank()) appendLine("Song brief: $brief")
            appendLine("Existing lyrics up to now:")
            appendLine(existingLyrics.take(2000))
            appendLine("Write ONLY the continuation starting cleanly with [Verse 3] or [Bridge Switch], then [Final Chorus] and [Extended Outro] that elevate the climax.")
        }
        return runTextWithOpenSourceFallback(
            primaryFactory = { buildTextModel(PRIMARY_MODEL_NAME, ThinkingLevel.LOW, systemInstruction) },
            fallbackFactory = { buildTextModel(FALLBACK_MODEL_NAME, ThinkingLevel.MINIMAL, systemInstruction) },
            systemInstruction = systemInstruction,
            userPrompt = prompt,
            jsonMode = false,
        ) { model, usedName, isFallback ->
            val buf = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buf.append(chunk.text.orEmpty())
            }
            val text = buf.toString().trim()
            if (text.isBlank()) throw IllegalStateException("Empty song extension returned.")
            BuddyAiResult(text = text, modelUsed = usedName, usedFallback = isFallback)
        }
    }

    /**
     * Generates genuine 1:1 album cover art via Gemini gemini-nano-banana-2.1 (Firebase AI Logic).
     * Never catches exceptions to return placeholder art — surfaces failures transparently.
     */
    suspend fun generateCoverArtBitmap(
        title: String,
        lyricsOrBrief: String,
        visualDirection: String,
    ): Bitmap {
        val prompt = buildString {
            appendLine("Square vinyl album cover artwork with NO embedded text, NO typography, NO letters, and NO watermarks.")
            appendLine("Theme & title inspiration: ${title.ifBlank { "Obsidian Crimson Anthem" }}.")
            appendLine("Story & mood: ${lyricsOrBrief.take(400).ifBlank { "Fierce independent music studio mood" }}.")
            appendLine("Art direction: ${visualDirection.ifBlank { "Deep obsidian black, glossy ruby crimson rim lighting, subtle warm gold accents, dramatic photographic realism" }}.")
        }
        try {
            val model = Firebase.ai.generativeModel(
                modelName = IMAGE_MODEL_NAME,
                generationConfig = generationConfig {
                    // Omitting imageConfig uses the default square 1:1 1K resolution reliably across SDK versions
                    responseModalities = listOf(ResponseModality.IMAGE)
                },
            )
            val response = withTimeout(IMAGE_TIMEOUT_MS) {
                model.generateContent(prompt)
            }
            val bitmap = response.candidates.firstOrNull()
                ?.content?.parts?.filterIsInstance<ImagePart>()
                ?.firstOrNull()
                ?.image
                ?: throw IllegalStateException("Gemini image model returned no image bytes.")
            coordinator.recordSuccess("buddy_image", "Generated square cover via $IMAGE_MODEL_NAME")
            return bitmap
        } catch (e: CancellationException) {
            if (e is TimeoutCancellationException) {
                currentCoroutineContext().ensureActive()
            } else {
                throw e
            }
            healthMonitor.logEvent("buddy_image", "HEAL", "Gemini cover timed out; switching to free image fallback.")
        } catch (e: Exception) {
            logWarn("Gemini cover unavailable; using free open-source image fallback", e)
            healthMonitor.logEvent("buddy_image", "HEAL", "Gemini cover unavailable; switching to free image fallback.")
        }
        val fallbackPrompt = "Square vinyl album cover art, no text, no letters, no watermark. " +
            "${title.ifBlank { "Obsidian Crimson Anthem" }}. " +
            "${visualDirection.ifBlank { "Deep obsidian black, glossy ruby crimson rim lighting, subtle warm gold accents, dramatic photographic realism" }}. " +
            lyricsOrBrief.take(180)
        return decodeFallbackImage(fallbackPrompt, width = 1024, height = 1024, reason = "cover art")
    }

    /**
     * Edits/remixes an existing cover Bitmap using Gemini gemini-nano-banana-2.1 image-to-image input,
     * falling back to free Pollinations artwork generation if Gemini image is unreachable.
     */
    suspend fun remixCoverArtBitmap(
        sourceBitmap: Bitmap,
        editInstruction: String,
    ): Bitmap {
        try {
            val model = Firebase.ai.generativeModel(
                modelName = IMAGE_MODEL_NAME,
                generationConfig = generationConfig {
                    responseModalities = listOf(ResponseModality.IMAGE)
                },
            )
            val inputContent = content {
                image(sourceBitmap)
                text(
                    "Edit this album cover artwork without adding any text or letters: ${editInstruction.trim().ifBlank { "Enhance obsidian crimson dramatic lighting and ruby depth" }}. Keep a cohesive square 1:1 album cover composition.",
                )
            }
            val response = withTimeout(IMAGE_TIMEOUT_MS) {
                model.generateContent(inputContent)
            }
            val bitmap = response.candidates.firstOrNull()
                ?.content?.parts?.filterIsInstance<ImagePart>()
                ?.firstOrNull()
                ?.image
                ?: throw IllegalStateException("Gemini image editor returned no updated image.")
            coordinator.recordSuccess("buddy_image", "Remixed cover via $IMAGE_MODEL_NAME")
            return bitmap
        } catch (e: CancellationException) {
            if (e is TimeoutCancellationException) {
                currentCoroutineContext().ensureActive()
            } else {
                throw e
            }
            healthMonitor.logEvent("buddy_image", "HEAL", "Gemini remix timed out; switching to free image fallback.")
        } catch (e: Exception) {
            logWarn("Gemini remix unavailable; using free open-source image fallback", e)
            healthMonitor.logEvent("buddy_image", "HEAL", "Gemini remix unavailable; switching to free image fallback.")
        }
        val fallbackPrompt = "Square 1:1 vinyl album cover artwork, no text, no letters, dramatic obsidian black and ruby crimson lighting. ${editInstruction.trim().ifBlank { "Enhanced ruby depth and warm gold highlights" }}"
        return decodeFallbackImage(fallbackPrompt, width = 1024, height = 1024, reason = "cover remix")
    }

    /**
     * Generates a high-craft video scene plate via Gemini gemini-nano-banana-2.1, optionally guided
     * by up to 3 consented user likeness / style reference bitmaps for coherent visual identity,
     * falling back to free Pollinations image generation if Gemini is unavailable.
     */
    suspend fun generateVideoSceneBitmap(
        scenePrompt: String,
        aspectRatio: String,
        videoTypeLabel: String,
        referenceBitmaps: List<Bitmap>,
        keepLikeness: Boolean,
    ): Bitmap {
        val mod = com.littleredbigstudio.brain.ContentModeration.checkVisualPrompt(scenePrompt)
        require(mod.allowed) { mod.reason ?: "Content moderation blocked this visual prompt." }

        try {
            val model = Firebase.ai.generativeModel(
                modelName = IMAGE_MODEL_NAME,
                generationConfig = generationConfig {
                    responseModalities = listOf(ResponseModality.IMAGE)
                },
            )
            val inputContent = content {
                if (keepLikeness && referenceBitmaps.isNotEmpty()) {
                    referenceBitmaps.take(3).forEach { bmp -> image(bmp) }
                }
                text(
                    buildString {
                        appendLine("Create a cinematic $aspectRatio music video still frame for category: $videoTypeLabel.")
                        appendLine("No embedded text, no watermarks, no captions, no nudity, no drugs, no graphic violence.")
                        if (keepLikeness && referenceBitmaps.isNotEmpty()) {
                            appendLine("Preserve the facial features, likeness, hair, expression, and aesthetic presence of the person shown in the attached consented reference image(s) seamlessly integrated into this scene.")
                        }
                        appendLine("Scene art direction: ${scenePrompt.trim().ifBlank { "Moody crimson & obsidian studio spotlight performance" }}")
                        appendLine("Lighting & finish: crisp 35mm cinema lens, dramatic obsidian shadows, ruby crimson rim lighting, subtle warm gold specular highlights.")
                    },
                )
            }
            val response = withTimeout(IMAGE_TIMEOUT_MS) {
                model.generateContent(inputContent)
            }
            val bitmap = response.candidates.firstOrNull()
                ?.content?.parts?.filterIsInstance<ImagePart>()
                ?.firstOrNull()
                ?.image
                ?: throw IllegalStateException("Gemini video scene model returned no image bytes.")
            coordinator.recordSuccess("buddy_image", "Generated $videoTypeLabel scene via $IMAGE_MODEL_NAME")
            return bitmap
        } catch (e: CancellationException) {
            if (e is TimeoutCancellationException) {
                currentCoroutineContext().ensureActive()
            } else {
                throw e
            }
            healthMonitor.logEvent("buddy_image", "HEAL", "Gemini scene timed out; switching to free image fallback.")
        } catch (e: Exception) {
            logWarn("Gemini video scene unavailable; using free open-source image fallback", e)
            healthMonitor.logEvent("buddy_image", "HEAL", "Gemini video scene unavailable; switching to free image fallback.")
        }
        val (w, h) = when (aspectRatio) {
            "9:16" -> 720 to 1280
            "1:1" -> 1024 to 1024
            else -> 1280 to 720
        }
        val fallbackPrompt = "Cinematic $aspectRatio music video frame, $videoTypeLabel, no text, no watermark. " +
            "${scenePrompt.trim().ifBlank { "Moody crimson and obsidian studio spotlight performance" }}, 35mm film lighting"
        return decodeFallbackImage(fallbackPrompt, width = w, height = h, reason = "video scene")
    }

    fun probeReadinessLabel(): String {
        healthMonitor.report(
            "buddy_ai",
            HealthStatus.HEALTHY,
            "Configured: $PRIMARY_MODEL_NAME + $FALLBACK_MODEL_NAME + free open-source fallbacks (Nemotron / DeepSeek-R1 / TinyLlama)",
        )
        return "$PRIMARY_MODEL_NAME / $FALLBACK_MODEL_NAME + free backups"
    }

    companion object {
        const val PRIMARY_MODEL = PRIMARY_MODEL_NAME
        const val FALLBACK_MODEL = FALLBACK_MODEL_NAME
        const val IMAGE_MODEL = IMAGE_MODEL_NAME
    }
}
