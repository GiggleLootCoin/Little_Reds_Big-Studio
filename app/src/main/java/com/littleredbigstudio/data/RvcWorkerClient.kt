package com.littleredbigstudio.data

import com.littleredbigstudio.brain.HealthStatus
import com.littleredbigstudio.brain.SelfHealingCoordinator
import com.littleredbigstudio.brain.SystemHealthMonitor
import com.littleredbigstudio.model.OwnerBuddyVoiceModel
import com.littleredbigstudio.model.OwnerWorkerConfig
import com.littleredbigstudio.model.RvcConversionSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

data class WorkerHealthResult(
    val reachable: Boolean,
    val statusLabel: String,
    val supportedEngines: List<String> = emptyList(),
)

data class WorkerSeparationResult(
    val instrumentalFile: File,
    val vocalsFile: File,
    val engineLabel: String,
)

/**
 * Modular Zero-Cost Processing Worker client bridging Little Red's Big Studio
 * to an Owner-configured self-hosted or free Google Colab GPU runner
 * (Applio / Ultimate-RVC / CoverGen / Demucs / Chatterbox / Qwen3-TTS).
 *
 * Security & Honesty guarantees:
 *  - No paid SaaS endpoints and no hardcoded secret tokens.
 *  - Rejects plain HTTP except localhost / loopback unless HTTPS is used (matches network security).
 *  - Never fakes neural RVC / Demucs output when no worker is connected; returns clear diagnostics.
 */
class RvcWorkerClient(
    private val healthMonitor: SystemHealthMonitor,
    private val coordinator: SelfHealingCoordinator,
) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .writeTimeout(120, TimeUnit.SECONDS)
        .build()

    fun isValidWorkerUrl(rawUrl: String): Boolean {
        val clean = rawUrl.trim()
        if (clean.isEmpty()) return false
        return clean.startsWith("https://")
    }

    suspend fun checkHealth(config: OwnerWorkerConfig): WorkerHealthResult = withContext(Dispatchers.IO) {
        val base = config.workerUrl.trim().trimEnd('/')
        if (!isValidWorkerUrl(base)) {
            val msg = if (base.startsWith("http://")) {
                "Worker URL must use HTTPS (e.g. Cloudflare Tunnel, Gradio share URL, or Ngrok HTTPS) for Android transport security."
            } else {
                "No self-hosted RVC / Colab HTTPS worker URL configured."
            }
            healthMonitor.report("rvc_worker", HealthStatus.UNAVAILABLE, msg)
            return@withContext WorkerHealthResult(false, msg)
        }
        val started = System.currentTimeMillis()
        runCatching {
            val req = Request.Builder()
                .url("$base/health")
                .apply {
                    if (config.sharedToken.isNotBlank()) {
                        header("Authorization", "Bearer ${config.sharedToken.trim()}")
                    }
                }
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw IllegalStateException("Worker HTTP ${resp.code}")
                }
                val json = runCatching { JSONObject(body) }.getOrNull()
                val enginesArr = json?.optJSONArray("engines")
                val engines = if (enginesArr != null) {
                    (0 until enginesArr.length()).map { enginesArr.getString(it) }
                } else {
                    listOf("RVC v2", "Demucs")
                }
                val latency = System.currentTimeMillis() - started
                val note = "Connected (${engines.joinToString(", ")}, ${latency}ms)"
                coordinator.recordSuccess("rvc_worker", note, latency)
                WorkerHealthResult(true, note, engines)
            }
        }.getOrElse { err ->
            val msg = "Worker unreachable: ${err.localizedMessage ?: "connection error"}"
            coordinator.recordFailure("rvc_worker", msg)
            WorkerHealthResult(false, msg)
        }
    }

    /**
     * Requests spoken Buddy TTS converted with the Owner's private trained voice model.
     * Saves resulting WAV privately inside cache/buddy_tts/ if successful.
     */
    suspend fun synthesizeBuddySpeechWav(
        text: String,
        model: OwnerBuddyVoiceModel,
        config: OwnerWorkerConfig,
        outputWavFile: File,
    ): Result<File> = withContext(Dispatchers.IO) {
        val base = config.workerUrl.trim().trimEnd('/')
        if (!isValidWorkerUrl(base)) {
            return@withContext Result.failure(
                IllegalStateException("Connect your private HTTPS RVC/Colab worker in Owner Controls to synthesize Buddy with ${model.displayName}."),
            )
        }
        val modelFile = File(model.primaryPath)
        if (!modelFile.exists()) {
            return@withContext Result.failure(IllegalStateException("Private model file missing from internal storage."))
        }
        runCatching {
            val multipart = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart("text", text)
                .addFormDataPart("architecture", model.architecture)
                .addFormDataPart("sample_rate", model.sampleRateHz.toString())
                .addFormDataPart("model_sha256", model.sha256)
                .addFormDataPart("model", modelFile.name, modelFile.asRequestBody("application/octet-stream".toMediaType()))
                .apply {
                    model.indexPath?.let { File(it) }?.takeIf { it.exists() }?.let { idx ->
                        addFormDataPart("index", idx.name, idx.asRequestBody("application/octet-stream".toMediaType()))
                    }
                }
                .build()

            val req = Request.Builder()
                .url("$base/buddy/tts")
                .apply {
                    if (config.sharedToken.isNotBlank()) header("Authorization", "Bearer ${config.sharedToken.trim()}")
                }
                .post(multipart)
                .build()

            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw IllegalStateException("Worker synthesis error HTTP ${resp.code}")
                }
                val bytes = resp.body?.bytes() ?: throw IllegalStateException("Empty WAV returned from worker.")
                if (bytes.size < 44) throw IllegalStateException("Malformed audio payload from worker.")
                outputWavFile.parentFile?.mkdirs()
                outputWavFile.writeBytes(bytes)
                coordinator.recordSuccess("rvc_worker", "Synthesized Buddy voice via ${model.displayName}")
                outputWavFile
            }
        }
    }

    /**
     * Neural Stem Separation (Demucs) via connected HTTPS worker.
     */
    suspend fun separateSongViaWorker(
        sourceAudioFile: File,
        quality: String,
        config: OwnerWorkerConfig,
        outInstrumentalWav: File,
        outVocalsWav: File,
    ): Result<WorkerSeparationResult> = withContext(Dispatchers.IO) {
        val base = config.workerUrl.trim().trimEnd('/')
        if (!isValidWorkerUrl(base)) {
            return@withContext Result.failure(IllegalStateException("Neural Demucs worker URL is not configured."))
        }
        runCatching {
            val multipart = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart("quality", quality)
                .addFormDataPart("audio", sourceAudioFile.name, sourceAudioFile.asRequestBody("audio/*".toMediaType()))
                .build()

            val req = Request.Builder()
                .url("$base/separate")
                .apply {
                    if (config.sharedToken.isNotBlank()) header("Authorization", "Bearer ${config.sharedToken.trim()}")
                }
                .post(multipart)
                .build()

            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) throw IllegalStateException("Demucs worker HTTP ${resp.code}")
                val payload = JSONObject(resp.body?.string().orEmpty())
                val instUrl = payload.getString("instrumental_url")
                val voxUrl = payload.getString("vocals_url")
                downloadAuthorizedFile(instUrl, config.sharedToken, outInstrumentalWav)
                downloadAuthorizedFile(voxUrl, config.sharedToken, outVocalsWav)
                WorkerSeparationResult(outInstrumentalWav, outVocalsWav, "Demucs Neural Worker ($quality)")
            }
        }
    }

    /**
     * Neural RVC singing/speech voice conversion via connected HTTPS worker.
     */
    suspend fun convertVocalsViaWorker(
        isolatedVocalFile: File,
        modelFile: File?,
        indexFile: File?,
        referenceSampleFile: File?,
        settings: RvcConversionSettings,
        config: OwnerWorkerConfig,
        outConvertedWav: File,
    ): Result<File> = withContext(Dispatchers.IO) {
        val base = config.workerUrl.trim().trimEnd('/')
        if (!isValidWorkerUrl(base)) {
            return@withContext Result.failure(IllegalStateException("Neural RVC HTTPS worker URL is not configured."))
        }
        runCatching {
            val builder = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart("vocals", isolatedVocalFile.name, isolatedVocalFile.asRequestBody("audio/*".toMediaType()))
                .addFormDataPart("index_rate", settings.similarityIndexRate.toString())
                .addFormDataPart("pitch", settings.pitchSemitones.toString())
                .addFormDataPart("formant_shift", settings.formantShift.toString())
                .addFormDataPart("retrieval_strength", settings.retrievalStrength.toString())
                .addFormDataPart("f0_method", settings.pitchMethod.lowercase())
                .addFormDataPart("embedder", settings.embedder.lowercase())
                .addFormDataPart("protect", settings.protectVoiceless.toString())
                .addFormDataPart("rms_mix_rate", settings.rmsMixEnvelope.toString())
                .addFormDataPart("autotune", settings.autotune.toString())
                .addFormDataPart("de_ess", settings.deEss.toString())
                .addFormDataPart("de_reverb", settings.deReverb.toString())
                .addFormDataPart("auto_pitch_key", settings.autoPitchKey)
                .addFormDataPart("harmony_mode", settings.harmonyMode)
                .addFormDataPart("harmony_mix", settings.harmonyMix.toString())

            if (modelFile != null && modelFile.exists()) {
                builder.addFormDataPart("model", modelFile.name, modelFile.asRequestBody("application/octet-stream".toMediaType()))
            }
            if (indexFile != null && indexFile.exists()) {
                builder.addFormDataPart("index", indexFile.name, indexFile.asRequestBody("application/octet-stream".toMediaType()))
            }
            if (referenceSampleFile != null && referenceSampleFile.exists()) {
                builder.addFormDataPart("reference_audio", referenceSampleFile.name, referenceSampleFile.asRequestBody("audio/*".toMediaType()))
            }

            val req = Request.Builder()
                .url("$base/rvc/convert")
                .apply {
                    if (config.sharedToken.isNotBlank()) header("Authorization", "Bearer ${config.sharedToken.trim()}")
                }
                .post(builder.build())
                .build()

            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) throw IllegalStateException("RVC worker HTTP ${resp.code}")
                val bytes = resp.body?.bytes() ?: throw IllegalStateException("Empty WAV returned from RVC worker.")
                if (bytes.size < 44) throw IllegalStateException("Invalid audio bytes from RVC worker.")
                outConvertedWav.parentFile?.mkdirs()
                outConvertedWav.writeBytes(bytes)
                outConvertedWav
            }
        }
    }

    /**
     * Triggers remote GPU RVC model training from validated user voice recordings when worker is online.
     */
    suspend fun trainVoiceModelViaWorker(
        profileName: String,
        sampleFiles: List<File>,
        sampleRateHz: Int,
        pitchMethod: String,
        config: OwnerWorkerConfig,
        outPthFile: File,
        outIndexFile: File,
    ): Result<Pair<File, File?>> = withContext(Dispatchers.IO) {
        val base = config.workerUrl.trim().trimEnd('/')
        if (!isValidWorkerUrl(base)) {
            return@withContext Result.failure(IllegalStateException("GPU training requires connecting your free Colab / Applio HTTPS worker in Owner Controls."))
        }
        runCatching {
            val builder = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart("profile_name", profileName)
                .addFormDataPart("sample_rate", sampleRateHz.toString())
                .addFormDataPart("f0_method", pitchMethod.lowercase())
            sampleFiles.filter { it.exists() }.forEachIndexed { idx, file ->
                builder.addFormDataPart("samples_$idx", file.name, file.asRequestBody("audio/*".toMediaType()))
            }

            val req = Request.Builder()
                .url("$base/rvc/train")
                .apply {
                    if (config.sharedToken.isNotBlank()) header("Authorization", "Bearer ${config.sharedToken.trim()}")
                }
                .post(builder.build())
                .build()

            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) throw IllegalStateException("Training worker HTTP ${resp.code}")
                val payload = JSONObject(resp.body?.string().orEmpty())
                downloadAuthorizedFile(payload.getString("model_url"), config.sharedToken, outPthFile)
                val idxUrl = payload.optString("index_url", "")
                val savedIdx = if (idxUrl.startsWith("https://")) {
                    downloadAuthorizedFile(idxUrl, config.sharedToken, outIndexFile)
                    outIndexFile
                } else {
                    null
                }
                outPthFile to savedIdx
            }
        }
    }

    private fun downloadAuthorizedFile(url: String, token: String, dest: File) {
        val req = Request.Builder()
            .url(url)
            .apply { if (token.isNotBlank()) header("Authorization", "Bearer ${token.trim()}") }
            .get()
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IllegalStateException("Asset download HTTP ${resp.code}")
            dest.parentFile?.mkdirs()
            resp.body?.byteStream()?.use { input ->
                dest.outputStream().use { out -> input.copyTo(out) }
            } ?: throw IllegalStateException("Empty download stream")
        }
    }
}
