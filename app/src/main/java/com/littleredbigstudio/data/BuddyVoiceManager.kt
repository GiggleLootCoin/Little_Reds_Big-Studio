package com.littleredbigstudio.data

import android.content.Context
import android.media.MediaPlayer
import android.net.Uri
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.littleredbigstudio.brain.HealthStatus
import com.littleredbigstudio.brain.SystemHealthMonitor
import com.littleredbigstudio.model.BuddyVoiceProfile
import com.littleredbigstudio.model.OwnerBuddyVoiceModel
import com.littleredbigstudio.model.OwnerWorkerConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

data class VoicePlaybackState(
    val engineReady: Boolean = false,
    val speaking: Boolean = false,
    val currentChunk: Int = 0,
    val totalChunks: Int = 0,
    val activeVoiceLabel: String = "Buddy (Emergency Device TTS fallback)",
    val usingTrainedModel: Boolean = false,
    val lastSpeechEndedAtMs: Long = 0L,
    val lastError: String? = null,
    val statusNote: String = "Initializing voice engine…",
)

/**
 * Reliable Buddy Voice Engine:
 * 1. Always prefers the Owner-approved private trained Buddy voice model when active + connected to
 *    a healthy HTTPS synthesis worker, delivering chunked WAV audio sequentially without cutoff.
 * 2. Prevents feedback loops via explicit [VoicePlaybackState.speaking] + cooldown timestamp so
 *    live microphone listeners never trigger on Buddy's own voice.
 * 3. Transparently discloses any worker unavailability or playback errors before falling back to
 *    device TextToSpeech strictly as an emergency fallback.
 */
class BuddyVoiceManager(
    context: Context,
    private val healthMonitor: SystemHealthMonitor,
    private val workerClient: RvcWorkerClient,
) : TextToSpeech.OnInitListener {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var tts: TextToSpeech? = TextToSpeech(appContext, this)
    private var activeMediaPlayer: MediaPlayer? = null
    private var speechJob: Job? = null
    private var totalQueued = 0
    private var activePrefix = ""

    private val _state = MutableStateFlow(VoicePlaybackState())
    val state: StateFlow<VoicePlaybackState> = _state.asStateFlow()

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            tts?.language = Locale.US
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                    val idx = utteranceId?.substringAfterLast("_")?.toIntOrNull()?.plus(1) ?: 1
                    _state.value = _state.value.copy(
                        speaking = true,
                        currentChunk = idx,
                        totalChunks = totalQueued,
                        usingTrainedModel = false,
                        statusNote = "Speaking $idx/$totalQueued via Emergency Device TTS fallback",
                    )
                }

                override fun onDone(utteranceId: String?) {
                    val idx = utteranceId?.substringAfterLast("_")?.toIntOrNull()?.plus(1) ?: totalQueued
                    if (idx >= totalQueued) {
                        _state.value = _state.value.copy(
                            speaking = false,
                            currentChunk = 0,
                            totalChunks = 0,
                            lastSpeechEndedAtMs = System.currentTimeMillis(),
                            statusNote = "Finished speaking complete response.",
                        )
                    }
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    _state.value = _state.value.copy(
                        speaking = false,
                        lastSpeechEndedAtMs = System.currentTimeMillis(),
                        lastError = "Device TTS reported a playback error.",
                        statusNote = "Device TTS reported a playback error.",
                    )
                    healthMonitor.report("voice_engine", HealthStatus.DEGRADED, "TTS chunk playback error")
                }
            })
            _state.value = _state.value.copy(
                engineReady = true,
                statusNote = "Ready — Emergency Device TTS fallback standby (import/connect trained Buddy model for full voice).",
            )
            healthMonitor.report(
                "voice_engine",
                HealthStatus.HEALTHY,
                "Emergency Device TTS standby ready; Owner private RVC model pipeline available.",
            )
        } else {
            _state.value = _state.value.copy(
                engineReady = false,
                lastError = "Device TTS unavailable on this handset.",
                statusNote = "Device TTS unavailable on this handset.",
            )
            healthMonitor.report("voice_engine", HealthStatus.UNAVAILABLE, "Device TextToSpeech init failed ($status)")
        }
    }

    fun speakComplete(
        text: String,
        voice: BuddyVoiceProfile,
        ownerModel: OwnerBuddyVoiceModel? = null,
        workerConfig: OwnerWorkerConfig = OwnerWorkerConfig(),
    ) {
        stop()
        val normalized = normalizePronunciation(cleanForSpeech(text))
        val chunks = splitIntoSpeakableChunks(normalized)
        if (chunks.isEmpty()) return

        // Route through the Owner-approved default trained Buddy voice model if selected + approved
        val isDefaultBuddySpeaker = voice.speakerId == "Buddy" || voice.speakerId == "Red"
        val shouldUseOwnerTrained = isDefaultBuddySpeaker &&
            ownerModel != null &&
            ownerModel.validated &&
            ownerModel.activeDefault &&
            File(ownerModel.primaryPath).exists()

        if (shouldUseOwnerTrained && workerClient.isValidWorkerUrl(workerConfig.workerUrl)) {
            speechJob = scope.launch {
                val success = playViaPrivateTrainedModel(chunks, ownerModel, workerConfig)
                if (!success) {
                    speakViaEmergencyTts(
                        chunks = chunks,
                        voice = voice,
                        fallbackReason = "Trained Buddy voice worker unreachable — using Emergency Device TTS fallback.",
                    )
                }
            }
            return
        }

        val reason = if (shouldUseOwnerTrained) {
            "Trained model '${ownerModel.displayName}' stored privately; HTTPS synthesis worker not connected — Emergency Device TTS fallback active."
        } else if (voice.mode == "clone" && !voice.referenceName.isNullOrBlank()) {
            "Custom clone reference loaded; Emergency Device TTS standby active until worker renders."
        } else {
            null
        }
        speakViaEmergencyTts(chunks, voice, fallbackReason = reason)
    }

    private suspend fun playViaPrivateTrainedModel(
        chunks: List<String>,
        ownerModel: OwnerBuddyVoiceModel,
        workerConfig: OwnerWorkerConfig,
    ): Boolean {
        val ttsCacheDir = File(appContext.cacheDir, "buddy_tts_private").apply { mkdirs() }
        totalQueued = chunks.size
        _state.value = _state.value.copy(
            speaking = true,
            currentChunk = 1,
            totalChunks = chunks.size,
            usingTrainedModel = true,
            activeVoiceLabel = "${ownerModel.displayName} (Trained RVC)",
            lastError = null,
            statusNote = "Synthesizing Buddy 1/${chunks.size} using ${ownerModel.displayName}…",
        )

        var currentIndex = 0
        while (currentIndex < chunks.size) {
            val chunkText = chunks[currentIndex]
            val chunkFile = File(ttsCacheDir, "chunk_${System.currentTimeMillis()}_$currentIndex.wav")
            var attempt = 0
            var synthSuccess = false
            var lastErrMsg: String? = null

            while (attempt < 2 && !synthSuccess) {
                attempt++
                val res = workerClient.synthesizeBuddySpeechWav(
                    text = chunkText,
                    model = ownerModel,
                    config = workerConfig,
                    outputWavFile = chunkFile,
                )
                if (res.isSuccess) {
                    synthSuccess = true
                } else {
                    lastErrMsg = res.exceptionOrNull()?.localizedMessage
                    if (attempt < 2) delay(350L)
                }
            }

            if (!synthSuccess) {
                _state.value = _state.value.copy(
                    speaking = false,
                    usingTrainedModel = false,
                    lastError = lastErrMsg ?: "Private Buddy voice synthesis failed.",
                    statusNote = lastErrMsg ?: "Private Buddy voice worker error.",
                )
                return false
            }

            _state.value = _state.value.copy(
                speaking = true,
                currentChunk = currentIndex + 1,
                totalChunks = chunks.size,
                usingTrainedModel = true,
                statusNote = "Speaking ${currentIndex + 1}/${chunks.size} via ${ownerModel.displayName} (${ownerModel.architecture})",
            )

            val played = playWavFileBlocking(chunkFile)
            runCatching { chunkFile.delete() }
            if (!played) return false
            currentIndex++
        }

        _state.value = _state.value.copy(
            speaking = false,
            currentChunk = 0,
            totalChunks = 0,
            usingTrainedModel = false,
            lastSpeechEndedAtMs = System.currentTimeMillis(),
            statusNote = "Finished speaking complete response via ${ownerModel.displayName}.",
        )
        return true
    }

    private suspend fun playWavFileBlocking(file: File): Boolean = withContext(Dispatchers.Main) {
        val latch = kotlinx.coroutines.CompletableDeferred<Boolean>()
        val mp = MediaPlayer()
        activeMediaPlayer = mp
        try {
            mp.setDataSource(appContext, Uri.fromFile(file))
            mp.setOnCompletionListener {
                runCatching { mp.release() }
                if (activeMediaPlayer === mp) activeMediaPlayer = null
                latch.complete(true)
            }
            mp.setOnErrorListener { _, _, _ ->
                runCatching { mp.release() }
                if (activeMediaPlayer === mp) activeMediaPlayer = null
                latch.complete(false)
                true
            }
            mp.prepareAsync()
            mp.setOnPreparedListener { it.start() }
            latch.await()
        } catch (e: CancellationException) {
            runCatching { mp.stop() }
            runCatching { mp.release() }
            if (activeMediaPlayer === mp) activeMediaPlayer = null
            throw e
        } catch (_: Exception) {
            runCatching { mp.release() }
            if (activeMediaPlayer === mp) activeMediaPlayer = null
            false
        }
    }

    private fun speakViaEmergencyTts(
        chunks: List<String>,
        voice: BuddyVoiceProfile,
        fallbackReason: String? = null,
    ) {
        val engine = tts ?: return
        if (!_state.value.engineReady) {
            _state.value = _state.value.copy(
                speaking = false,
                lastError = "Device TTS engine is not ready yet.",
                statusNote = "Voice engine is not ready yet.",
            )
            return
        }
        engine.language = localeFor(voice.language)
        engine.setPitch(pitchFor(voice.speakerId))
        engine.setSpeechRate(rateFor(voice.mood))

        val label = if (voice.speakerId == "Buddy" || voice.speakerId == "Red") {
            "Buddy (Emergency Device TTS fallback)"
        } else {
            "${voice.speakerId} (Device TTS fallback)"
        }

        totalQueued = chunks.size
        activePrefix = "buddy_${System.currentTimeMillis()}"
        _state.value = _state.value.copy(
            speaking = true,
            currentChunk = 1,
            totalChunks = chunks.size,
            usingTrainedModel = false,
            activeVoiceLabel = label,
            lastError = fallbackReason,
            statusNote = fallbackReason ?: "Speaking 1/${chunks.size} via $label",
        )

        chunks.forEachIndexed { index, chunk ->
            val mode = if (index == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
            engine.speak(chunk, mode, null, "${activePrefix}_$index")
        }
    }

    fun stop() {
        speechJob?.cancel()
        speechJob = null
        runCatching { activeMediaPlayer?.stop() }
        runCatching { activeMediaPlayer?.release() }
        activeMediaPlayer = null
        runCatching { tts?.stop() }
        _state.value = _state.value.copy(
            speaking = false,
            currentChunk = 0,
            totalChunks = 0,
            usingTrainedModel = false,
            lastSpeechEndedAtMs = System.currentTimeMillis(),
            statusNote = "Speech stopped.",
        )
    }

    fun shutdown() {
        stop()
        runCatching { tts?.shutdown() }
        tts = null
    }

    private fun localeFor(language: String): Locale = when (language) {
        "Spanish" -> Locale.forLanguageTag("es-ES")
        "French" -> Locale.FRANCE
        "German" -> Locale.GERMANY
        "Italian" -> Locale.ITALY
        "Portuguese" -> Locale.forLanguageTag("pt-BR")
        "Chinese" -> Locale.CHINESE
        "Japanese" -> Locale.JAPANESE
        "Korean" -> Locale.KOREAN
        "Russian" -> Locale.forLanguageTag("ru-RU")
        else -> Locale.US
    }

    private fun pitchFor(speakerId: String): Float = when (speakerId) {
        "Uncle_Fu" -> 0.80f
        "Ryan" -> 0.90f
        "Aiden", "Dylan" -> 1.05f
        "Vivian", "Ono_Anna" -> 1.15f
        "Serena", "Sohee" -> 1.08f
        "Eric" -> 0.96f
        else -> 1.0f
    }

    private fun rateFor(mood: String): Float = when (mood) {
        "calm", "reassuring", "serious" -> 0.92f
        "energetic", "excited", "playful" -> 1.06f
        else -> 0.98f
    }

    companion object {
        fun cleanForSpeech(raw: String): String = raw
            .replace(Regex("""https?://\S+"""), "link in chat")
            .replace(Regex("""[*_`#]+"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()

        /** Normalizes studio terminology so Buddy pronounces RVC, LUFS, BPM, and brand terms naturally. */
        fun normalizePronunciation(clean: String): String = clean
            .replace(Regex("""\bRVC\b"""), "R V C")
            .replace(Regex("""\bLUFS\b"""), "lufs")
            .replace(Regex("""\bBPM\b"""), "beats per minute")
            .replace(Regex("""\bDSP\b"""), "D S P")
            .replace(Regex("""\bWAV\b"""), "wave")
            .replace(Regex("""\bSTFT\b"""), "spectral")

        /**
         * Splits long text cleanly across natural sentence boundaries so neither trained WAV synthesis
         * nor device TTS ever cuts off long answers.
         */
        fun splitIntoSpeakableChunks(text: String, maxChars: Int = 340): List<String> {
            val clean = text.trim()
            if (clean.isEmpty()) return emptyList()
            if (clean.length <= maxChars) return listOf(clean)

            val sentences = clean.split(Regex("(?<=[.!?])\\s+"))
            val chunks = mutableListOf<String>()
            val current = StringBuilder()

            for (sentence in sentences) {
                val part = sentence.trim()
                if (part.isEmpty()) continue
                if (part.length > maxChars) {
                    if (current.isNotEmpty()) {
                        chunks.add(current.toString().trim())
                        current.clear()
                    }
                    var remaining = part
                    while (remaining.length > maxChars) {
                        val cut = remaining.lastIndexOf(' ', maxChars).takeIf { it > maxChars / 2 } ?: maxChars
                        chunks.add(remaining.substring(0, cut).trim())
                        remaining = remaining.substring(cut).trim()
                    }
                    if (remaining.isNotEmpty()) current.append(remaining)
                } else if (current.isEmpty()) {
                    current.append(part)
                } else if (current.length + 1 + part.length <= maxChars) {
                    current.append(' ').append(part)
                } else {
                    chunks.add(current.toString().trim())
                    current.clear()
                    current.append(part)
                }
            }
            if (current.isNotEmpty()) chunks.add(current.toString().trim())
            return chunks
        }
    }
}
