package com.littleredbigstudio.data

import android.graphics.Bitmap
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
import org.json.JSONObject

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

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel, String, Boolean) -> T,
    ): T {
        if (!coordinator.canAttempt("buddy_ai")) {
            throw IllegalStateException("Buddy AI circuit breaker is temporarily open after repeated failures. Wait a moment or reset in Owner Health Dashboard.")
        }
        val started = System.currentTimeMillis()
        try {
            val out = withTimeout(PRIMARY_TIMEOUT_MS) {
                block(primary, PRIMARY_MODEL_NAME, false)
            }
            coordinator.recordSuccess("buddy_ai", "Active ($PRIMARY_MODEL_NAME)", System.currentTimeMillis() - started)
            return out
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; failing over to $FALLBACK_MODEL_NAME", e)
            healthMonitor.logEvent("buddy_ai", "HEAL", "Primary timed out; failing over to $FALLBACK_MODEL_NAME")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientFailure(e)) {
                coordinator.recordFailure("buddy_ai", e.localizedMessage ?: "Non-transient AI error")
                throw e
            }
            Log.w(TAG, "Primary model transient failure; failing over to $FALLBACK_MODEL_NAME", e)
            healthMonitor.logEvent("buddy_ai", "HEAL", "Transient primary error; failing over to $FALLBACK_MODEL_NAME")
        }

        if (!SelfHealingCoordinator.isApprovedFailover(PRIMARY_MODEL_NAME, FALLBACK_MODEL_NAME)) {
            throw IllegalStateException("Fallback route blocked by policy.")
        }
        return try {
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

    suspend fun streamChatReply(
        systemInstruction: String,
        history: List<BuddyMessage>,
        userMessage: String,
        researchSources: List<ResearchSource>,
        attachedImages: List<Bitmap>,
        onChunk: (String) -> Unit,
    ): BuddyAiResult {
        val primary = buildTextModel(PRIMARY_MODEL_NAME, ThinkingLevel.LOW, systemInstruction)
        val fallback = buildTextModel(FALLBACK_MODEL_NAME, ThinkingLevel.MINIMAL, systemInstruction)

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

        return runWithFallback(primary, fallback) { model, usedName, isFallback ->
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
        val primary = buildTextModel(PRIMARY_MODEL_NAME, ThinkingLevel.LOW, systemInstruction)
        val fallback = buildTextModel(FALLBACK_MODEL_NAME, ThinkingLevel.MINIMAL, systemInstruction)

        val prompt = buildString {
            appendLine("Write complete, original, emotionally resonant song lyrics for the creator.")
            if (title.isNotBlank()) appendLine("Working title: $title")
            appendLine("Creative brief: ${brief.ifBlank { "Obsidian crimson anthem about self-belief, rhythm, and rising strong" }}")
            if (durationHintSeconds != null) {
                appendLine("Target length: roughly $durationHintSeconds seconds of vocal phrasing.")
            }
            appendLine("Structure clearly with [Verse 1], [Chorus], [Verse 2], [Pre-Chorus] or [Bridge], [Final Chorus], and [Outro]. Avoid clichés and corporate filler.")
        }

        return runWithFallback(primary, fallback) { model, usedName, isFallback ->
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
        val primary = buildJsonModel(PRIMARY_MODEL_NAME, ThinkingLevel.LOW, storyboardSchema, maxTokens, systemInstruction)
        val fallback = buildJsonModel(FALLBACK_MODEL_NAME, ThinkingLevel.MINIMAL, storyboardSchema, maxTokens, systemInstruction)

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

        val jsonText = runWithFallback(primary, fallback) { model, _, _ ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }
        if (jsonText.isBlank()) throw IllegalStateException("Model returned empty storyboard JSON.")
        val root = JSONObject(jsonText)
        val arr = root.getJSONArray("scenes")
        return (0 until arr.length()).map { idx ->
            val obj = arr.getJSONObject(idx)
            StoryboardScene(
                number = obj.optInt("number", idx + 1),
                timestampLabel = obj.optString("timestampLabel", "${idx * 10}s-${(idx + 1) * 10}s"),
                shotType = obj.optString("shotType", "medium shot"),
                action = obj.optString("action", direction),
                lighting = obj.optString("lighting", "obsidian black with crimson key light"),
                videoPrompt = obj.optString("videoPrompt", direction),
            )
        }
    }

    suspend fun generateYouTubePrep(
        systemInstruction: String,
        trackTitle: String,
        brief: String,
        lyrics: String,
    ): YouTubePrepState {
        val primary = buildJsonModel(PRIMARY_MODEL_NAME, ThinkingLevel.LOW, youtubeSchema, 4096, systemInstruction)
        val fallback = buildJsonModel(FALLBACK_MODEL_NAME, ThinkingLevel.MINIMAL, youtubeSchema, 4096, systemInstruction)

        val prompt = buildString {
            appendLine("Generate a complete YouTube Partner Programme release kit for the creator.")
            appendLine("Track / video title: ${trackTitle.ifBlank { "New Release" }}")
            appendLine("Brief: ${brief.ifBlank { "Original music release created in Little Red's Big Studio" }}")
            if (lyrics.isNotBlank()) appendLine("Lyrics preview: ${lyrics.take(900)}")
            appendLine("Keep visual art direction sleek, dramatic, obsidian and crimson with subtle gold warmth (no cosmic/globe/planet motifs).")
        }

        val jsonText = runWithFallback(primary, fallback) { model, _, _ ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }
        if (jsonText.isBlank()) throw IllegalStateException("Model returned empty YouTube prep JSON.")
        val obj = JSONObject(jsonText)
        return YouTubePrepState(
            videoTitle = obj.optString("videoTitle"),
            description = obj.optString("description"),
            tags = obj.optString("tags"),
            hookScript = obj.optString("hookScript"),
            thumbnailBrief = obj.optString("thumbnailBrief"),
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
        val primary = buildJsonModel(PRIMARY_MODEL_NAME, ThinkingLevel.LOW, songConceptSchema, 6144, systemInstruction)
        val fallback = buildJsonModel(FALLBACK_MODEL_NAME, ThinkingLevel.MINIMAL, songConceptSchema, 6144, systemInstruction)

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

        var used = PRIMARY_MODEL_NAME
        val jsonText = runWithFallback(primary, fallback) { model, usedName, _ ->
            used = usedName
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }
        val obj = JSONObject(jsonText)
        return GeneratedSongConcept(
            title = obj.optString("title").trim().ifBlank { "Crimson Pulse" },
            brief = obj.optString("brief").trim(),
            lyrics = obj.optString("lyrics").trim(),
            coverPrompt = obj.optString("coverPrompt").trim(),
            modelUsed = used,
        )
    }

    suspend fun regenerateSongSection(
        systemInstruction: String,
        sectionName: String,
        spec: SongCreationSpec,
        fullLyrics: String,
        brief: String,
    ): BuddyAiResult {
        val primary = buildTextModel(PRIMARY_MODEL_NAME, ThinkingLevel.LOW, systemInstruction)
        val fallback = buildTextModel(FALLBACK_MODEL_NAME, ThinkingLevel.MINIMAL, systemInstruction)
        val prompt = buildString {
            appendLine("Write a fresh, stronger alternative for ONLY the [$sectionName] section of this ${spec.genre} (${spec.mood}, ${spec.bpm} BPM, ${spec.vocalStyle}) track.")
            if (brief.isNotBlank()) appendLine("Brief: $brief")
            appendLine("Current song draft for context:")
            appendLine(fullLyrics.take(1800))
            appendLine("Return ONLY the replacement [$sectionName] block starting with [$sectionName].")
        }
        return runWithFallback(primary, fallback) { model, usedName, isFallback ->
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
        val primary = buildTextModel(PRIMARY_MODEL_NAME, ThinkingLevel.LOW, systemInstruction)
        val fallback = buildTextModel(FALLBACK_MODEL_NAME, ThinkingLevel.MINIMAL, systemInstruction)
        val prompt = buildString {
            appendLine("Extend this existing song seamlessly (${spec.genre}, ${spec.mood}, ${spec.musicalKey}, ${spec.timeSignature}, ${spec.bpm} BPM).")
            if (spec.excludeStyles.isNotBlank()) appendLine("Exclude styles: ${spec.excludeStyles}")
            if (brief.isNotBlank()) appendLine("Song brief: $brief")
            appendLine("Existing lyrics up to now:")
            appendLine(existingLyrics.take(2000))
            appendLine("Write ONLY the continuation starting cleanly with [Verse 3] or [Bridge Switch], then [Final Chorus] and [Extended Outro] that elevate the climax.")
        }
        return runWithFallback(primary, fallback) { model, usedName, isFallback ->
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
        val model = Firebase.ai.generativeModel(
            modelName = IMAGE_MODEL_NAME,
            generationConfig = generationConfig {
                // Omitting imageConfig uses the default square 1:1 1K resolution reliably across SDK versions
                responseModalities = listOf(ResponseModality.IMAGE)
            },
        )
        val prompt = buildString {
            appendLine("Square vinyl album cover artwork with NO embedded text, NO typography, NO letters, and NO watermarks.")
            appendLine("Theme & title inspiration: ${title.ifBlank { "Obsidian Crimson Anthem" }}.")
            appendLine("Story & mood: ${lyricsOrBrief.take(400).ifBlank { "Fierce independent music studio mood" }}.")
            appendLine("Art direction: ${visualDirection.ifBlank { "Deep obsidian black, glossy ruby crimson rim lighting, subtle warm gold accents, dramatic photographic realism" }}.")
        }
        val response = withTimeout(IMAGE_TIMEOUT_MS) {
            model.generateContent(prompt)
        }
        val bitmap = response.candidates.firstOrNull()
            ?.content?.parts?.filterIsInstance<ImagePart>()
            ?.firstOrNull()
            ?.image
            ?: throw IllegalStateException("Gemini image model returned no image bytes. Retry or upload custom cover art.")
        coordinator.recordSuccess("buddy_image", "Generated square cover via $IMAGE_MODEL_NAME")
        return bitmap
    }

    /**
     * Edits/remixes an existing cover Bitmap using Gemini gemini-nano-banana-2.1 image-to-image input.
     */
    suspend fun remixCoverArtBitmap(
        sourceBitmap: Bitmap,
        editInstruction: String,
    ): Bitmap {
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
    }

    /**
     * Generates a high-craft video scene plate via Gemini gemini-nano-banana-2.1, optionally guided
     * by up to 3 consented user likeness / style reference bitmaps for coherent visual identity.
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
    }

    fun probeReadinessLabel(): String {
        healthMonitor.report(
            "buddy_ai",
            HealthStatus.HEALTHY,
            "Configured: $PRIMARY_MODEL_NAME + $FALLBACK_MODEL_NAME + $IMAGE_MODEL_NAME (App Check active)",
        )
        return "$PRIMARY_MODEL_NAME / $FALLBACK_MODEL_NAME"
    }

    companion object {
        const val PRIMARY_MODEL = PRIMARY_MODEL_NAME
        const val FALLBACK_MODEL = FALLBACK_MODEL_NAME
        const val IMAGE_MODEL = IMAGE_MODEL_NAME
    }
}
