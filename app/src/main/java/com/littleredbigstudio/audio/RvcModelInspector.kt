package com.littleredbigstudio.audio

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import java.util.zip.ZipInputStream

enum class RvcArchitecture(val label: String, val expectedFeatureDim: Int) {
    RVC_V2("RVC v2 (ContentVec 768-dim)", 768),
    RVC_V1("RVC v1 (HuBERT 256-dim)", 256),
    ONNX_RVC("ONNX RVC", 768),
    SAFETENSORS_RVC("Safetensors Checkpoint", 768),
    UNKNOWN("Unrecognized / Non-RVC Checkpoint", 0),
}

data class RvcModelInspectionResult(
    val valid: Boolean,
    val fileName: String,
    val extension: String,
    val fileSizeBytes: Long,
    val sha256: String,
    val architecture: RvcArchitecture,
    val sampleRateHz: Int,
    val f0PitchGuided: Boolean?,
    val embedderHint: String,
    val detectedKeyCount: Int,
    val indexCompatible: Boolean?,
    val indexDimHint: Int?,
    val issues: List<String>,
    val summary: String,
)

/**
 * Inspects uploaded voice-model binaries (.pth PyTorch ZIP archives, .onnx, .safetensors),
 * optional .index FAISS retrieval files, and optional .json config files.
 * Never assumes any file ending in .pth is automatically compatible with RVC.
 */
object RvcModelInspector {
    private val SUPPORTED_MODEL_EXTS = setOf("pth", "onnx", "safetensors")
    private val FAISS_INDEX_MAGICS = setOf("IxF2", "IxFI", "IwFl", "IxPQ", "IHNf", "IvFl", "IxMP")

    fun inspectModelBundle(
        primaryFile: File,
        primaryName: String,
        indexFile: File? = null,
        indexName: String? = null,
        configFile: File? = null,
    ): RvcModelInspectionResult {
        val ext = primaryName.substringAfterLast('.', "").lowercase()
        val sizeBytes = primaryFile.length()
        val sha = sha256Hex(primaryFile)
        val issues = mutableListOf<String>()

        if (!primaryFile.exists() || sizeBytes <= 64L) {
            return RvcModelInspectionResult(
                valid = false,
                fileName = primaryName,
                extension = ext,
                fileSizeBytes = sizeBytes,
                sha256 = sha,
                architecture = RvcArchitecture.UNKNOWN,
                sampleRateHz = 0,
                f0PitchGuided = null,
                embedderHint = "Unknown",
                detectedKeyCount = 0,
                indexCompatible = null,
                indexDimHint = null,
                issues = listOf("Model file is empty or unreadable."),
                summary = "Rejected: unreadable or empty file.",
            )
        }

        if (ext !in SUPPORTED_MODEL_EXTS) {
            return RvcModelInspectionResult(
                valid = false,
                fileName = primaryName,
                extension = ext,
                fileSizeBytes = sizeBytes,
                sha256 = sha,
                architecture = RvcArchitecture.UNKNOWN,
                sampleRateHz = 0,
                f0PitchGuided = null,
                embedderHint = "Unknown",
                detectedKeyCount = 0,
                indexCompatible = null,
                indexDimHint = null,
                issues = listOf("Unsupported format '.$ext'. Expected .pth (RVC v1/v2), .onnx, or .safetensors."),
                summary = "Rejected: unsupported format .$ext",
            )
        }

        var configSampleRate = 0
        var configVersion = ""
        var configF0: Boolean? = null
        if (configFile != null && configFile.exists()) {
            runCatching {
                val obj = Json.parseToJsonElement(configFile.readText(Charsets.UTF_8)).jsonObject
                val srFromRoot = obj["sr"]?.jsonPrimitive?.intOrNull
                    ?: obj["sample_rate"]?.jsonPrimitive?.intOrNull
                val srFromData = (obj["data"] as? JsonObject)?.get("sampling_rate")?.jsonPrimitive?.intOrNull
                configSampleRate = srFromRoot ?: srFromData ?: 0
                configVersion = obj["version"]?.jsonPrimitive?.contentOrNull.orEmpty()
                obj["f0"]?.jsonPrimitive?.intOrNull?.let { configF0 = it == 1 }
            }.onFailure {
                issues.add("Config JSON could not be parsed cleanly: ${it.localizedMessage}")
            }
        }

        var architecture = RvcArchitecture.UNKNOWN
        var detectedSr = configSampleRate
        var f0Guided: Boolean? = configF0
        var embedderHint = "Unknown"
        var keyCount = 0

        when (ext) {
            "pth" -> {
                val parsed = inspectPyTorchZip(primaryFile)
                if (!parsed.isPyTorchZip) {
                    issues.add("File ends in .pth but is NOT a valid PyTorch ZIP checkpoint (corrupted, HTML error page, or legacy pickle).")
                } else {
                    keyCount = parsed.keys.size
                    val textBlob = parsed.picklePrintableText
                    val hasRvcSynthKeys = parsed.hasAnyKey(
                        "enc_p", "dec.ups", "dec.resblocks", "weight", "flow.flows", "emb_g",
                    ) || ("enc_p" in textBlob && ("dec" in textBlob || "flow" in textBlob))

                    val isSupportModelNotSynth = ("hubert" in primaryName.lowercase() && !hasRvcSynthKeys) ||
                        ("rmvpe" in primaryName.lowercase() && !hasRvcSynthKeys) ||
                        ("demucs" in textBlob.lowercase() && !hasRvcSynthKeys)

                    if (isSupportModelNotSynth || !hasRvcSynthKeys) {
                        issues.add(
                            "PyTorch checkpoint does not match an RVC synthesizer state_dict (missing enc_p / dec / flow weights). " +
                                "Make sure you didn't upload a base HuBERT/RMVPE/Demucs file or an incompatible model.",
                        )
                    } else {
                        val isV2 = configVersion.equals("v2", ignoreCase = true) ||
                            "emb_phone" in textBlob && ("768" in textBlob || "v2" in textBlob.lowercase()) ||
                            "v2" in primaryName.lowercase()
                        val isV1 = configVersion.equals("v1", ignoreCase = true) ||
                            (!isV2 && ("256" in textBlob || "v1" in primaryName.lowercase()))
                        architecture = when {
                            isV2 -> RvcArchitecture.RVC_V2
                            isV1 -> RvcArchitecture.RVC_V1
                            else -> RvcArchitecture.RVC_V2
                        }
                        embedderHint = when {
                            "spin" in textBlob.lowercase() || "spin" in primaryName.lowercase() -> "Spin (Speaker-Invariant)"
                            architecture == RvcArchitecture.RVC_V2 -> "ContentVec (768-dim)"
                            else -> "HuBERT Base (256-dim)"
                        }
                        if (detectedSr == 0) {
                            detectedSr = when {
                                "48k" in textBlob || "48000" in textBlob || "48k" in primaryName.lowercase() -> 48000
                                "32k" in textBlob || "32000" in textBlob || "32k" in primaryName.lowercase() -> 32000
                                else -> 40000
                            }
                        }
                        if (f0Guided == null) {
                            f0Guided = when {
                                "emb_pitch" in textBlob || "f0" in textBlob -> true
                                else -> true
                            }
                        }
                    }
                }
            }

            "onnx" -> {
                val headBytes = readPrefixBytes(primaryFile, 256)
                val headText = headBytes.toString(Charsets.ISO_8859_1)
                val looksOnnx = headBytes.size >= 16 && ("pytorch" in headText.lowercase() || "onnx" in headText.lowercase() || hasProtoFieldMarkers(headBytes))
                if (!looksOnnx) {
                    issues.add("File does not look like a valid ONNX protobuf graph.")
                } else {
                    architecture = RvcArchitecture.ONNX_RVC
                    embedderHint = "ContentVec / ONNX graph"
                    if (detectedSr == 0) detectedSr = 40000
                    f0Guided = f0Guided ?: true
                    keyCount = 1
                }
            }

            "safetensors" -> {
                val st = inspectSafetensorsHeader(primaryFile)
                if (st == null) {
                    issues.add("Invalid Safetensors binary header (expected 8-byte header size + JSON tensor table).")
                } else {
                    keyCount = st.tensorCount
                    val hasRvcKeys = st.keys.any { "enc_p" in it || "dec" in it || "flow" in it }
                    if (!hasRvcKeys) {
                        issues.add("Safetensors file does not contain RVC synthesizer tensors (enc_p / dec / flow).")
                    } else {
                        architecture = RvcArchitecture.SAFETENSORS_RVC
                        embedderHint = if (st.has768Dim) "ContentVec (768-dim)" else "HuBERT (256-dim)"
                        if (detectedSr == 0) detectedSr = 40000
                        f0Guided = f0Guided ?: true
                    }
                }
            }
        }

        var indexCompatible: Boolean? = null
        var indexDimHint: Int? = null
        if (indexFile != null && indexFile.exists()) {
            val idxInfo = inspectFaissIndex(indexFile)
            if (!idxInfo.valid) {
                indexCompatible = false
                issues.add("Matching .index file '${indexName ?: indexFile.name}' does not have a valid FAISS header (${idxInfo.magic}).")
            } else {
                indexDimHint = idxInfo.dimensionHint
                val expected = architecture.expectedFeatureDim
                if (expected > 0 && idxInfo.dimensionHint != null && idxInfo.dimensionHint != expected) {
                    indexCompatible = false
                    issues.add(
                        "Index feature dimension (${idxInfo.dimensionHint}-dim) mismatches model architecture (${architecture.label}).",
                    )
                } else {
                    indexCompatible = true
                }
            }
        }

        val valid = issues.isEmpty() && architecture != RvcArchitecture.UNKNOWN
        val srLabel = if (detectedSr > 0) "${detectedSr / 1000}kHz" else "Unknown SR"
        val pitchLabel = when (f0Guided) {
            true -> "F0 Pitch-Guided"
            false -> "Non-F0"
            null -> "Pitch Unknown"
        }
        val summary = if (valid) {
            "${architecture.label} · $srLabel · $pitchLabel · $embedderHint" +
                if (indexCompatible == true) " + Verified FAISS .index" else ""
        } else {
            issues.firstOrNull() ?: "Model verification failed."
        }

        return RvcModelInspectionResult(
            valid = valid,
            fileName = primaryName,
            extension = ext,
            fileSizeBytes = sizeBytes,
            sha256 = sha,
            architecture = architecture,
            sampleRateHz = detectedSr,
            f0PitchGuided = f0Guided,
            embedderHint = embedderHint,
            detectedKeyCount = keyCount,
            indexCompatible = indexCompatible,
            indexDimHint = indexDimHint,
            issues = issues,
            summary = summary,
        )
    }

    private data class PyTorchZipInfo(
        val isPyTorchZip: Boolean,
        val keys: Set<String>,
        val picklePrintableText: String,
    ) {
        fun hasAnyKey(vararg hints: String): Boolean =
            hints.any { hint -> picklePrintableText.contains(hint) || keys.any { it.contains(hint) } }
    }

    private fun inspectPyTorchZip(file: File): PyTorchZipInfo {
        return runCatching {
            val entries = mutableSetOf<String>()
            val pklBuilder = StringBuilder()
            ZipInputStream(file.inputStream().buffered()).use { zis ->
                var entry = zis.nextEntry
                var count = 0
                while (entry != null && count < 4096) {
                    entries.add(entry.name)
                    if (entry.name.endsWith("data.pkl") || entry.name.endsWith(".pkl")) {
                        val buf = ByteArray(262_144)
                        val read = zis.read(buf)
                        if (read > 0) {
                            // Extract readable ASCII identifiers from pickle stream
                            val sb = StringBuilder()
                            for (i in 0 until read) {
                                val c = buf[i].toInt() and 0xFF
                                sb.append(if (c in 32..126) c.toChar() else ' ')
                            }
                            pklBuilder.append(sb)
                        }
                    }
                    count++
                    entry = zis.nextEntry
                }
            }
            val looksPyTorch = entries.any { it.endsWith("data.pkl") || it.contains("/data/") || it.endsWith("/version") }
            PyTorchZipInfo(
                isPyTorchZip = looksPyTorch,
                keys = entries,
                picklePrintableText = pklBuilder.toString(),
            )
        }.getOrDefault(PyTorchZipInfo(false, emptySet(), ""))
    }

    private data class SafetensorsInfo(
        val tensorCount: Int,
        val keys: Set<String>,
        val has768Dim: Boolean,
    )

    private fun inspectSafetensorsHeader(file: File): SafetensorsInfo? = runCatching {
        RandomAccessFile(file, "r").use { raf ->
            if (raf.length() < 16) return null
            val lenBytes = ByteArray(8)
            raf.readFully(lenBytes)
            val headerLen = ByteBuffer.wrap(lenBytes).order(ByteOrder.LITTLE_ENDIAN).long
            if (headerLen <= 2 || headerLen > 8_000_000 || headerLen + 8 > raf.length()) return null
            val headerBytes = ByteArray(headerLen.toInt())
            raf.readFully(headerBytes)
            val raw = String(headerBytes, Charsets.UTF_8)
            val obj = Json.parseToJsonElement(raw).jsonObject
            val keys = obj.keys.filter { it != "__metadata__" }.toSet()
            SafetensorsInfo(
                tensorCount = keys.size,
                keys = keys,
                has768Dim = raw.contains("768"),
            )
        }
    }.getOrNull()

    private data class FaissIndexInfo(
        val valid: Boolean,
        val magic: String,
        val dimensionHint: Int?,
    )

    private fun inspectFaissIndex(file: File): FaissIndexInfo = runCatching {
        RandomAccessFile(file, "r").use { raf ->
            if (raf.length() < 16) return FaissIndexInfo(false, "too_small", null)
            val buf = ByteArray(16)
            raf.readFully(buf)
            val magic = String(buf, 0, 4, Charsets.US_ASCII)
            val dim = ByteBuffer.wrap(buf, 4, 4).order(ByteOrder.LITTLE_ENDIAN).int
            val dimHint = if (dim in setOf(256, 768, 192, 512, 1024)) dim else null
            FaissIndexInfo(
                valid = magic in FAISS_INDEX_MAGICS,
                magic = magic,
                dimensionHint = dimHint,
            )
        }
    }.getOrDefault(FaissIndexInfo(false, "unreadable", null))

    private fun hasProtoFieldMarkers(bytes: ByteArray): Boolean =
        bytes.size >= 4 && ((bytes[0].toInt() and 0x07) == 0 || (bytes[0].toInt() and 0x07) == 2)

    private fun readPrefixBytes(file: File, maxBytes: Int): ByteArray = runCatching {
        file.inputStream().use { input ->
            val buf = ByteArray(maxBytes)
            val n = input.read(buf)
            if (n > 0) buf.copyOf(n) else ByteArray(0)
        }
    }.getOrDefault(ByteArray(0))

    fun sha256Hex(file: File): String = runCatching {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered().use { input ->
            val buf = ByteArray(8192)
            while (true) {
                val read = input.read(buf)
                if (read <= 0) break
                digest.update(buf, 0, read)
            }
        }
        digest.digest().joinToString("") { "%02x".format(it) }
    }.getOrDefault("")
}
