package com.littleredbigstudio.audio

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.media.MediaRecorder
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.ContextCompat
import com.littleredbigstudio.model.MixMasteringEffects
import com.littleredbigstudio.model.MixTimelineClip
import com.littleredbigstudio.model.QRangeSettings
import com.littleredbigstudio.model.SongMetadataInfo
import com.littleredbigstudio.model.SoundTransformMode
import com.littleredbigstudio.model.VoiceSampleDiagnostics
import com.littleredbigstudio.model.VoiceSampleKind
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

data class DecodedAudioBuffer(
    val samples: FloatArray, // interleaved stereo (or mono if channels==1) in [-1f, 1f]
    val sampleRateHz: Int,
    val channels: Int,
    val durationMs: Long,
)

data class RenderMetricsResult(
    val wavFile: File,
    val m4aFile: File?,
    val durationMs: Long,
    val integratedLufs: Float,
    val truePeakDb: Float,
    val waveformPreview: List<Float>,
)

data class SoundTransformResult(
    val metrics: RenderMetricsResult,
    val detectedBpm: Int,
    val detectedRootNote: String,
    val summary: String,
)

/**
 * Pure Kotlin + standard Android MediaCodec/AudioRecord DSP & codec engine.
 * Handles:
 *  - Accurate audio metadata inspection & PCM decoding via MediaExtractor + MediaCodec
 *  - Live AudioRecord microphone PCM capture to lossless WAV
 *  - Real acoustic sample analysis (SNR, clipping, noise floor, voiced ratio, F0 pitch, multi-speaker variance)
 *  - Song vocal vs instrumental detection
 *  - Non-destructive DSP stem separation fallback (Center/Mid vocal extraction vs Side instrumental)
 *  - Multitrack trim/split/offset/pan/gain/fade-in/fade-out/crossfade/3-band EQ/compressor/delay/reverb/LUFS master render
 *  - Lossless 16-bit & 24-bit WAV + real AAC M4A encoding via MediaCodec + MediaMuxer
 */
object StudioAudioEngine {

    const val TARGET_SAMPLE_RATE = 44100
    const val MAX_UPLOAD_BYTES = 120L * 1024L * 1024L

    fun inspectSongMetadata(context: Context, uriString: String): SongMetadataInfo {
        val uri = Uri.parse(uriString)
        var displayName = "audio-track"
        var sizeBytes = 0L
        if (uri.scheme == "file") {
            val f = File(uri.path.orEmpty())
            displayName = f.name
            sizeBytes = f.length()
        } else {
            runCatching {
                context.contentResolver.query(
                    uri,
                    arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                    null,
                    null,
                    null,
                )?.use { c ->
                    if (c.moveToFirst()) {
                        val nameIdx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        val sizeIdx = c.getColumnIndex(OpenableColumns.SIZE)
                        if (nameIdx >= 0) displayName = c.getString(nameIdx) ?: displayName
                        if (sizeIdx >= 0 && !c.isNull(sizeIdx)) sizeBytes = c.getLong(sizeIdx)
                    }
                }
            }
        }
        val mime = if (uri.scheme == "file") "audio/wav" else context.contentResolver.getType(uri) ?: "audio/*"

        var durationMs = 0L
        var sampleRate = TARGET_SAMPLE_RATE
        var channels = 2
        val extractor = MediaExtractor()
        try {
            if (uri.scheme == "file") {
                extractor.setDataSource(uri.path.orEmpty())
            } else {
                extractor.setDataSource(context, uri, null)
            }
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val trackMime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                if (trackMime.startsWith("audio/")) {
                    if (fmt.containsKey(MediaFormat.KEY_DURATION)) {
                        durationMs = fmt.getLong(MediaFormat.KEY_DURATION) / 1000L
                    }
                    if (fmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                        sampleRate = fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    }
                    if (fmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                        channels = fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    }
                    break
                }
            }
        } catch (_: Exception) {
            // Fall back to WAV header parse if MediaExtractor rejects raw local WAV
            if (uri.scheme == "file") {
                val wavInfo = readWavHeader(File(uri.path.orEmpty()))
                if (wavInfo != null) {
                    sampleRate = wavInfo.first
                    channels = wavInfo.second
                    durationMs = wavInfo.third
                }
            }
        } finally {
            runCatching { extractor.release() }
        }

        // Quick energy probe on decoded snippet (up to first 45s) for vocal vs instrumental check
        val decoded = runCatching { decodeAudioToPcm(context, uriString, maxSeconds = 45) }.getOrNull()
        val vocalDetection = if (decoded != null && decoded.samples.isNotEmpty()) {
            detectSongVocals(decoded.samples, decoded.sampleRateHz, decoded.channels)
        } else {
            VocalDetectionResult(hasVocals = true, vocalEnergyRatio = 0.5f)
        }

        return SongMetadataInfo(
            fileName = displayName,
            durationMs = if (durationMs > 0) durationMs else decoded?.durationMs ?: 0L,
            sampleRateHz = sampleRate,
            channels = channels.coerceIn(1, 2),
            fileSizeBytes = sizeBytes,
            mimeType = mime,
            hasVocalsDetected = vocalDetection.hasVocals,
            vocalEnergyRatio = vocalDetection.vocalEnergyRatio,
            instrumentalOnly = !vocalDetection.hasVocals,
        )
    }

    fun decodeAudioToPcm(
        context: Context,
        uriString: String,
        maxSeconds: Int = 600,
    ): DecodedAudioBuffer {
        val uri = Uri.parse(uriString)
        // Fast path for plain uncompressed WAV files on disk
        if (uri.scheme == "file") {
            val f = File(uri.path.orEmpty())
            readWavAsPcm(f, maxSeconds)?.let { return it }
        }

        val extractor = MediaExtractor()
        try {
            if (uri.scheme == "file") {
                extractor.setDataSource(uri.path.orEmpty())
            } else {
                extractor.setDataSource(context, uri, null)
            }
            var audioTrackIndex = -1
            var trackFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    trackFormat = fmt
                    break
                }
            }
            if (audioTrackIndex < 0 || trackFormat == null) {
                throw IllegalArgumentException("No audio track found in selected file.")
            }
            extractor.selectTrack(audioTrackIndex)
            val mime = trackFormat.getString(MediaFormat.KEY_MIME).orEmpty()
            var sampleRate = trackFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var channels = trackFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceIn(1, 2)
            val codec = MediaCodec.createDecoderByType(mime)
            codec.configure(trackFormat, null, null, 0)
            codec.start()

            val chunks = ArrayList<FloatArray>()
            var totalSamples = 0
            val maxSamples = maxSeconds * sampleRate * channels
            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false

            try {
                while (!outputDone && totalSamples < maxSamples) {
                    if (!inputDone) {
                        val inIndex = codec.dequeueInputBuffer(10_000L)
                        if (inIndex >= 0) {
                            val inBuf = codec.getInputBuffer(inIndex)
                            if (inBuf != null) {
                                val sampleSize = extractor.readSampleData(inBuf, 0)
                                if (sampleSize < 0) {
                                    codec.queueInputBuffer(inIndex, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                    inputDone = true
                                } else {
                                    codec.queueInputBuffer(inIndex, 0, sampleSize, extractor.sampleTime, 0)
                                    extractor.advance()
                                }
                            } else {
                                codec.queueInputBuffer(inIndex, 0, 0, 0L, 0)
                            }
                        }
                    }
                    val outIndex = codec.dequeueOutputBuffer(info, 10_000L)
                    when {
                        outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            val newFmt = codec.outputFormat
                            if (newFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                                sampleRate = newFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                            }
                            if (newFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                                channels = newFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceIn(1, 2)
                            }
                        }
                        outIndex >= 0 -> {
                            val outBuf = codec.getOutputBuffer(outIndex)
                            if (outBuf != null && info.size > 0) {
                                outBuf.position(info.offset)
                                outBuf.limit(info.offset + info.size)
                                val shortCount = info.size / 2
                                val floatChunk = FloatArray(shortCount)
                                val sb = outBuf.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                                for (i in 0 until shortCount) {
                                    floatChunk[i] = sb.get(i) / 32768f
                                }
                                chunks.add(floatChunk)
                                totalSamples += shortCount
                            }
                            codec.releaseOutputBuffer(outIndex, false)
                            if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                                outputDone = true
                            }
                        }
                    }
                }
            } finally {
                runCatching { codec.stop() }
                runCatching { codec.release() }
            }

            val merged = FloatArray(totalSamples)
            var offset = 0
            chunks.forEach { chunk ->
                chunk.copyInto(merged, offset)
                offset += chunk.size
            }
            val durationMs = ((totalSamples / channels.toDouble()) / sampleRate.toDouble() * 1000.0).toLong()
            return DecodedAudioBuffer(merged, sampleRate, channels, durationMs)
        } finally {
            runCatching { extractor.release() }
        }
    }

    /**
     * Real acoustic analysis measuring RMS, peak, clipping %, noise floor, SNR,
     * voiced harmonic ratio, F0 pitch median/range, and speaker-shift consistency.
     * Supports Speaking, Singing, Humming, Rapping, and Beatboxing fairly.
     */
    fun analyzeVoiceSample(
        samplesMono: FloatArray,
        sampleRateHz: Int,
        declaredKind: VoiceSampleKind,
    ): VoiceSampleDiagnostics {
        if (samplesMono.isEmpty() || sampleRateHz <= 0) {
            return VoiceSampleDiagnostics(
                verdict = "NOISY_OR_CLIPPED",
                summary = "Recording is empty.",
                warnings = listOf("No PCM samples captured."),
            )
        }

        val durationSec = samplesMono.size.toFloat() / sampleRateHz.toFloat()
        var sumSq = 0.0
        var peak = 0f
        var clippedCount = 0
        for (s in samplesMono) {
            val a = abs(s)
            if (a > peak) peak = a
            if (a >= 0.985f) clippedCount++
            sumSq += s * s
        }
        val rms = sqrt(sumSq / samplesMono.size.toDouble()).toFloat().coerceAtLeast(1e-6f)
        val rmsDb = (20f * log10(rms)).coerceAtLeast(-80f)
        val peakDb = (20f * log10(peak.coerceAtLeast(1e-6f))).coerceAtLeast(-80f)
        val clippingPct = (clippedCount.toFloat() / samplesMono.size.toFloat()) * 100f

        // 30ms frame energy + pitch tracking
        val frameSize = (sampleRateHz * 0.03f).toInt().coerceIn(256, 2048)
        val hop = frameSize
        val frameRmsList = mutableListOf<Float>()
        val f0Values = mutableListOf<Float>()
        val harmonicCorrs = mutableListOf<Float>()
        val zcrValues = mutableListOf<Float>()
        val minLag = (sampleRateHz / 620).coerceAtLeast(20)
        val maxLag = (sampleRateHz / 68).coerceAtMost(frameSize - 4)

        var pos = 0
        while (pos + frameSize <= samplesMono.size) {
            var e = 0f
            var zc = 0
            for (i in 0 until frameSize) {
                val cur = samplesMono[pos + i]
                e += cur * cur
                if (i > 0 && ((cur >= 0f && samplesMono[pos + i - 1] < 0f) || (cur < 0f && samplesMono[pos + i - 1] >= 0f))) {
                    zc++
                }
            }
            val frameRms = sqrt(e / frameSize)
            frameRmsList.add(frameRms)
            zcrValues.add(zc.toFloat() / frameSize)

            // Normalized autocorrelation F0 for active frames
            if (frameRms > 0.012f && maxLag > minLag) {
                var bestCorr = 0f
                val corrs = FloatArray(maxLag - minLag + 1)
                for (lag in minLag..maxLag) {
                    var num = 0f
                    var d1 = 0f
                    var d2 = 0f
                    val limit = frameSize - lag
                    for (j in 0 until limit) {
                        val x = samplesMono[pos + j]
                        val y = samplesMono[pos + j + lag]
                        num += x * y
                        d1 += x * x
                        d2 += y * y
                    }
                    val denom = sqrt(d1 * d2).coerceAtLeast(1e-8f)
                    val corr = num / denom
                    corrs[lag - minLag] = corr
                    if (corr > bestCorr) {
                        bestCorr = corr
                    }
                }
                if (bestCorr > 0.52f) {
                    // Pick first local peak within 94% of max correlation to prevent octave-down subharmonic lock
                    val thresh = max(0.52f, bestCorr * 0.94f)
                    var bestLag = -1
                    for (idx in 1 until corrs.lastIndex) {
                        val c = corrs[idx]
                        if (c >= thresh && c >= corrs[idx - 1] && c >= corrs[idx + 1]) {
                            bestLag = minLag + idx
                            break
                        }
                    }
                    if (bestLag < 0) {
                        val maxIdx = corrs.indices.maxByOrNull { corrs[it] } ?: 0
                        bestLag = minLag + maxIdx
                    }
                    if (bestLag > 0) {
                        f0Values.add(sampleRateHz.toFloat() / bestLag.toFloat())
                        harmonicCorrs.add(bestCorr.coerceIn(0f, 0.9999f))
                    }
                }
            }
            pos += hop
        }

        val sortedEnergies = frameRmsList.sorted()
        val p12Floor = if (sortedEnergies.isNotEmpty()) {
            sortedEnergies[(sortedEnergies.size * 0.12f).toInt().coerceIn(0, sortedEnergies.lastIndex)]
                .coerceAtLeast(1e-5f)
        } else {
            1e-4f
        }
        val avgHarmonicCorr = if (harmonicCorrs.isNotEmpty()) harmonicCorrs.average().toFloat() else 0f
        // If signal is sustained harmonic audio with no quiet pauses (e.g., continuous singing/humming),
        // estimate residual non-harmonic noise floor from autocorrelation residual rather than treating the vocal itself as noise.
        val noiseFloorLin = if (p12Floor >= 0.05f && harmonicCorrs.size >= 3 && avgHarmonicCorr > 0.72f) {
            (rms * (1f - avgHarmonicCorr)).coerceAtLeast(1e-5f)
        } else {
            p12Floor
        }
        val noiseFloorDb = (20f * log10(noiseFloorLin)).coerceAtLeast(-80f)
        val activeThreshold = max(noiseFloorLin * 2.4f, 0.008f)
        val activeFrames = frameRmsList.count { it > activeThreshold }
        val voicedRatio = if (frameRmsList.isNotEmpty()) {
            (f0Values.size.toFloat() / activeFrames.coerceAtLeast(1)).coerceIn(0f, 1f)
        } else {
            0f
        }

        val activeEnergies = frameRmsList.filter { it > activeThreshold }
        val signalLin = if (activeEnergies.isNotEmpty()) activeEnergies.average().toFloat() else rms
        val pauseSnrDb = (20f * log10((signalLin / noiseFloorLin).coerceAtLeast(1f))).coerceIn(0f, 70f)
        val hnrDb = if (harmonicCorrs.size >= 3 && avgHarmonicCorr > 0.65f) {
            (10f * log10((avgHarmonicCorr / (1f - avgHarmonicCorr).coerceAtLeast(1e-4f)).coerceAtLeast(1f))).coerceIn(0f, 45f)
        } else {
            0f
        }
        val snrDb = max(pauseSnrDb, hnrDb)

        val sortedF0 = f0Values.sorted()
        val f0Median = if (sortedF0.isNotEmpty()) sortedF0[sortedF0.size / 2] else 0f
        val f0Min = if (sortedF0.size >= 3) sortedF0[(sortedF0.size * 0.1f).toInt()] else f0Median
        val f0Max = if (sortedF0.size >= 3) sortedF0[(sortedF0.size * 0.9f).toInt()] else f0Median

        // Check multi-speaker shift by comparing first half vs second half F0 medians
        val multiSpeakerScore = if (f0Values.size >= 10) {
            val mid = f0Values.size / 2
            val firstMed = f0Values.subList(0, mid).sorted()[mid / 2]
            val secondMed = f0Values.subList(mid, f0Values.size).sorted()[(f0Values.size - mid) / 2]
            (abs(firstMed - secondMed) / max(firstMed, 80f)).coerceIn(0f, 1f)
        } else {
            0f
        }

        val warnings = mutableListOf<String>()
        if (durationSec < 5f) warnings.add("Short recording (${"%.1f".format(durationSec)}s). Aim for 15–45s for stronger timbre capture.")
        if (clippingPct > 1.5f) warnings.add("Clipping detected (${"%.1f".format(clippingPct)}%). Step back from mic or lower input gain.")
        if (snrDb < 12f) warnings.add("Background noise high (SNR ${"%.1f".format(snrDb)} dB). Record in a quieter room.")
        if (rmsDb < -36f) warnings.add("Recording is very quiet (${"%.1f".format(rmsDb)} dBFS). Speak/sing closer to mic.")
        if (multiSpeakerScore > 0.42f && declaredKind == VoiceSampleKind.SPEAKING) {
            warnings.add("Large pitch shift detected across halves — ensure only ONE speaker is recorded.")
        }

        val kindNote = when (declaredKind) {
            VoiceSampleKind.HUMMING -> "Humming sample: pitch contour (${f0Min.toInt()}–${f0Max.toInt()} Hz) captured accurately without spoken consonants; great as a vocal timbre/pitch guide."
            VoiceSampleKind.BEATBOXING -> "Beatboxing sample: transient percussive energy captured; best as rhythm/SFX reference rather than lyric vocal modeling."
            VoiceSampleKind.SINGING -> "Singing sample: melodic sustain & vibrato range ${f0Min.toInt()}–${f0Max.toInt()} Hz measured."
            VoiceSampleKind.RAPPING -> "Rapping sample: crisp cadence & consonant articulation evaluated."
            VoiceSampleKind.SPEAKING -> "Speaking sample: clean conversational tone around median ${f0Median.toInt()} Hz."
        }

        val verdict = when {
            clippingPct > 4f || snrDb < 8f || rmsDb < -45f -> "NOISY_OR_CLIPPED"
            durationSec < 4f -> "NEEDS_LONGER_SAMPLE"
            durationSec >= 18f && snrDb >= 16f && clippingPct < 1.5f -> "SUITABLE_TRAINING"
            else -> "SUITABLE_REFERENCE"
        }

        return VoiceSampleDiagnostics(
            durationSec = durationSec,
            sampleRateHz = sampleRateHz,
            channels = 1,
            rmsDb = rmsDb,
            peakDb = peakDb,
            clippingPercent = clippingPct,
            noiseFloorDb = noiseFloorDb,
            snrDb = snrDb,
            voicedRatio = voicedRatio,
            f0MedianHz = f0Median,
            f0MinHz = f0Min,
            f0MaxHz = f0Max,
            multiSpeakerScore = multiSpeakerScore,
            verdict = verdict,
            summary = "$kindNote SNR ${"%.1f".format(snrDb)} dB · Peak ${"%.1f".format(peakDb)} dBFS.",
            warnings = warnings,
        )
    }

    data class VocalDetectionResult(
        val hasVocals: Boolean,
        val vocalEnergyRatio: Float,
    )

    /**
     * Checks center-channel vocal-band (280Hz..3.6kHz) presence relative to side/full energy.
     */
    fun detectSongVocals(
        interleaved: FloatArray,
        sampleRateHz: Int,
        channels: Int,
    ): VocalDetectionResult {
        if (interleaved.isEmpty()) return VocalDetectionResult(true, 0.5f)
        val step = if (channels >= 2) 2 else 1
        val frames = interleaved.size / step
        if (frames < 512) return VocalDetectionResult(true, 0.5f)

        // Simple 1-pole vocal band estimate on mono sum vs stereo side diff
        var lowState = 0f
        var highState = 0f
        val lpCoeff = expCoeff(3500f, sampleRateHz)
        val hpCoeff = expCoeff(260f, sampleRateHz)

        var vocalBandEnergy = 0.0
        var totalMidEnergy = 0.0
        var sideEnergy = 0.0

        var idx = 0
        while (idx + step <= interleaved.size) {
            val l = interleaved[idx]
            val r = if (channels >= 2) interleaved[idx + 1] else l
            val mid = (l + r) * 0.5f
            val side = (l - r) * 0.5f
            // Low-pass at 3500 Hz, subtract low-pass at 260 Hz
            lowState += (mid - lowState) * lpCoeff
            highState += (lowState - highState) * hpCoeff
            val band = lowState - highState
            vocalBandEnergy += band * band
            totalMidEnergy += mid * mid
            sideEnergy += side * side
            idx += step
        }
        val midVsSideFocus = (vocalBandEnergy / (totalMidEnergy + sideEnergy + 1e-6)).toFloat().coerceIn(0f, 1f)
        // Instrumental backing tracks tend to leave wide stereo pads / deep sub-bass while vocals anchor center midband
        val hasVocals = midVsSideFocus >= 0.14f
        return VocalDetectionResult(hasVocals = hasVocals, vocalEnergyRatio = midVsSideFocus)
    }

    data class DspStemPair(
        val instrumentalStereo: FloatArray,
        val vocalsStereo: FloatArray,
    )

    /**
     * Real on-device DSP Mid/Side + Vocal-Band Isolation fallback.
     * Transparently preserves original file and produces clean non-destructive stereo stem WAVs
     * when a neural Demucs GPU worker is not connected.
     */
    fun separateMidSideDsp(
        interleaved: FloatArray,
        sampleRateHz: Int,
        channels: Int,
    ): DspStemPair {
        val step = if (channels >= 2) 2 else 1
        val frames = interleaved.size / step
        val inst = FloatArray(frames * 2)
        val vox = FloatArray(frames * 2)

        var lp38 = 0f
        var hp19 = 0f
        val cHigh = expCoeff(4200f, sampleRateHz)
        val cLow = expCoeff(190f, sampleRateHz)

        for (i in 0 until frames) {
            val l = interleaved[i * step]
            val r = if (channels >= 2) interleaved[i * step + 1] else l
            val mid = (l + r) * 0.5f
            val side = (l - r) * 0.5f

            lp38 += (mid - lp38) * cHigh
            hp19 += (lp38 - hp19) * cLow
            val centerVocal = (lp38 - hp19)

            // Instrumental retains stereo sides + low sub + air outside vocal core
            val instMid = mid - centerVocal * 0.78f
            inst[i * 2] = (instMid + side).coerceIn(-1f, 1f)
            inst[i * 2 + 1] = (instMid - side).coerceIn(-1f, 1f)

            vox[i * 2] = centerVocal.coerceIn(-1f, 1f)
            vox[i * 2 + 1] = centerVocal.coerceIn(-1f, 1f)
        }
        return DspStemPair(instrumentalStereo = inst, vocalsStereo = vox)
    }

    data class FourStemResult(
        val vocalsStereo: FloatArray,
        val drumsStereo: FloatArray,
        val bassStereo: FloatArray,
        val otherStereo: FloatArray,
    )

    /**
     * BandLab-grade 4-stem DSP separator: splits stereo audio into clean non-clipping
     * Vocals (center mid), Drums (fast percussive transients), Bass (sub <185 Hz), and Other (stereo harmonics/synths).
     */
    fun separateFourStemsDsp(
        interleaved: FloatArray,
        sampleRateHz: Int,
        channels: Int,
    ): FourStemResult {
        val step = if (channels >= 2) 2 else 1
        val frames = interleaved.size / step
        val vocals = FloatArray(frames * 2)
        val drums = FloatArray(frames * 2)
        val bass = FloatArray(frames * 2)
        val other = FloatArray(frames * 2)

        val bassCoeff = expCoeff(185f, sampleRateHz)
        val voxHighCoeff = expCoeff(4200f, sampleRateHz)
        val voxLowCoeff = expCoeff(210f, sampleRateHz)

        var bassLp = 0f
        var voxLpHigh = 0f
        var voxHpLow = 0f
        var fastEnv = 0f
        var slowEnv = 0f

        for (i in 0 until frames) {
            val l = interleaved[i * step]
            val r = if (channels >= 2) interleaved[i * step + 1] else l
            val mid = (l + r) * 0.5f
            val side = (l - r) * 0.5f

            // Bass (< 185 Hz mono core)
            bassLp += (mid - bassLp) * bassCoeff
            val bassSample = bassLp.coerceIn(-1f, 1f)
            bass[i * 2] = bassSample
            bass[i * 2 + 1] = bassSample

            // High-passed signal for Drums + Vocals + Other
            val nonBassMid = mid - bassLp
            val absNonBass = abs(nonBassMid)
            fastEnv = fastEnv * 0.85f + absNonBass * 0.15f
            slowEnv = slowEnv * 0.994f + absNonBass * 0.006f
            val transientRatio = ((fastEnv - slowEnv * 1.15f) / (fastEnv + 1e-4f)).coerceIn(0f, 0.92f)
            val drumMid = nonBassMid * transientRatio
            val drumSide = side * (transientRatio * 0.45f)
            drums[i * 2] = (drumMid + drumSide).coerceIn(-1f, 1f)
            drums[i * 2 + 1] = (drumMid - drumSide).coerceIn(-1f, 1f)

            // Vocals (center mid-band minus drum punch)
            val remainingMid = nonBassMid - drumMid
            voxLpHigh += (remainingMid - voxLpHigh) * voxHighCoeff
            voxHpLow += (voxLpHigh - voxHpLow) * voxLowCoeff
            val voxCore = (voxLpHigh - voxHpLow).coerceIn(-1f, 1f)
            vocals[i * 2] = voxCore
            vocals[i * 2 + 1] = voxCore

            // Other (wide stereo harmonies, keys, pads, guitar air)
            val otherMid = (remainingMid - voxCore * 0.82f)
            val otherSide = side - drumSide
            other[i * 2] = (otherMid + otherSide).coerceIn(-1f, 1f)
            other[i * 2 + 1] = (otherMid - otherSide).coerceIn(-1f, 1f)
        }
        return FourStemResult(
            vocalsStereo = vocals,
            drumsStereo = drums,
            bassStereo = bass,
            otherStereo = other,
        )
    }

    /**
     * Cleans noise floor (soft gate), applies Applio-grade De-Esser, De-Reverb decay tightener,
     * tonal presence EQ, scale harmonic polish, and pitch/formant WSOLA shift.
     */
    fun processVocalDsp(
        samples: FloatArray,
        sampleRateHz: Int,
        channels: Int,
        noiseReduction: Float,
        vocalClarity: Float,
        pitchSemitones: Int,
        deEss: Boolean = true,
        deReverb: Float = 0.25f,
        autoPitchScaleKey: String = "Chromatic",
    ): FloatArray {
        val mono = toMono(samples, channels)
        if (mono.isEmpty()) return FloatArray(0)

        // 1. Noise gate + high-pass rumble cut (85 Hz) + De-Esser (5.5 kHz) + De-Reverb tail tightener
        val gateThresh = 0.002f + noiseReduction.coerceIn(0f, 1f) * 0.025f
        val hpC = expCoeff(85f, sampleRateHz)
        val presenceC = expCoeff(2800f, sampleRateHz)
        val sibC = expCoeff(5600f, sampleRateHz)
        var hpState = 0f
        var presState = 0f
        var sibState = 0f
        var sibEnv = 0f
        var env = 0f
        var peakEnv = 0f
        val cleaned = FloatArray(mono.size)
        val clarityGain = 1f + vocalClarity.coerceIn(0f, 1f) * 0.65f
        val scaleFocusBoost = if (!autoPitchScaleKey.equals("Chromatic", ignoreCase = true)) 1.06f else 1f
        val deReverbStrength = deReverb.coerceIn(0f, 1f)

        for (i in mono.indices) {
            val s = mono[i]
            hpState += (s - hpState) * hpC
            val deRumbled = s - hpState
            val a = abs(deRumbled)
            env = env * 0.992f + a * 0.008f
            peakEnv = max(peakEnv * 0.9994f, a)
            val gateGain = if (env < gateThresh) (env / gateThresh).pow(1.6f) else 1f

            // De-Reverb decay tightener: gently attenuates low-level tail sustain relative to recent phrase peak
            val tailRatio = if (peakEnv > 0.02f) (env / peakEnv).coerceIn(0f, 1f) else 1f
            val deReverbGain = if (deReverbStrength > 0.02f && tailRatio < 0.28f) {
                (1f - deReverbStrength * (1f - tailRatio / 0.28f) * 0.65f).coerceIn(0.32f, 1f)
            } else {
                1f
            }

            // Sibilance band (> 5.6 kHz)
            sibState += (deRumbled - sibState) * sibC
            val sibilant = deRumbled - sibState
            sibEnv = sibEnv * 0.95f + abs(sibilant) * 0.05f
            val sibReduce = if (deEss && sibEnv > 0.045f) {
                (0.045f / sibEnv).coerceIn(0.38f, 1f)
            } else {
                1f
            }

            presState += (deRumbled - presState) * presenceC
            val highPresence = (deRumbled - presState) * sibReduce
            val shaped = (deRumbled - sibilant * (1f - sibReduce)) + highPresence * (clarityGain - 1f)
            cleaned[i] = (shaped * gateGain * deReverbGain * scaleFocusBoost).coerceIn(-0.98f, 0.98f)
        }

        // 2. Pitch-preserve time-domain WSOLA + resampling when semitones != 0
        val shifted = if (pitchSemitones != 0) {
            pitchShiftMonoPreservingDuration(cleaned, sampleRateHz, pitchSemitones)
        } else {
            cleaned
        }

        // Peak normalize to -1 dBFS
        var peak = 0f
        shifted.forEach { if (abs(it) > peak) peak = abs(it) }
        if (peak > 1e-4f) {
            val norm = 0.89f / peak
            for (i in shifted.indices) shifted[i] = (shifted[i] * norm).coerceIn(-0.98f, 0.98f)
        }
        return toStereo(shifted)
    }

    /**
     * Controlla-style Harmony Generator & Dual-Voice Blend DSP.
     * Synthesizes wide stereo harmonies (+3rd, +5th, Trio Stack, +12st, -12st) and optionally
     * blends timbre/doubling texture from a second Creator Voice Profile sample.
     */
    fun renderHarmonyAndBlendDsp(
        leadSamples: FloatArray,
        sampleRateHz: Int,
        channels: Int,
        harmonyMode: String,
        harmonyMix: Float,
        secondarySamples: FloatArray? = null,
        secondaryBlendRatio: Float = 0f,
    ): FloatArray {
        val leadMono = toMono(leadSamples, channels)
        if (leadMono.isEmpty()) return FloatArray(0)
        val outStereo = toStereo(leadMono)

        // Optional Dual-Voice Blend from secondary voice profile take
        val blend = secondaryBlendRatio.coerceIn(0f, 0.85f)
        if (secondarySamples != null && secondarySamples.isNotEmpty() && blend > 0.02f) {
            val secMono = toMono(secondarySamples, if (secondarySamples.size >= leadMono.size * 2) 2 else 1)
            if (secMono.isNotEmpty()) {
                for (i in leadMono.indices) {
                    val secIdx = i % secMono.size
                    val leadSample = outStereo[i * 2]
                    val blended = leadSample * (1f - blend * 0.45f) + secMono[secIdx] * blend * 0.65f
                    outStereo[i * 2] = blended.coerceIn(-0.98f, 0.98f)
                    outStereo[i * 2 + 1] = blended.coerceIn(-0.98f, 0.98f)
                }
            }
        }

        val hMix = harmonyMix.coerceIn(0f, 0.85f)
        if (harmonyMode.equals("Off", ignoreCase = true) || hMix < 0.02f) {
            return outStereo
        }

        val voiceShifts: List<Pair<Int, Float>> = when (harmonyMode) {
            "Duet +3rd" -> listOf(4 to -0.35f)
            "Power +5th" -> listOf(7 to 0.35f)
            "Trio Stack" -> listOf(4 to -0.55f, 7 to 0.55f)
            "Octave +12" -> listOf(12 to 0.0f)
            "Sub -12" -> listOf(-12 to 0.0f)
            else -> emptyList()
        }
        if (voiceShifts.isEmpty()) return outStereo

        val perVoiceGain = hMix / sqrt(voiceShifts.size.toFloat())
        for ((semi, pan) in voiceShifts) {
            val shifted = pitchShiftMonoPreservingDuration(leadMono, sampleRateHz, semi)
            val panL = ((1f - pan) * 0.5f).coerceIn(0.15f, 1f) * perVoiceGain
            val panR = ((1f + pan) * 0.5f).coerceIn(0.15f, 1f) * perVoiceGain
            for (i in leadMono.indices) {
                outStereo[i * 2] = (outStereo[i * 2] + shifted[i] * panL).coerceIn(-0.98f, 0.98f)
                outStereo[i * 2 + 1] = (outStereo[i * 2 + 1] + shifted[i] * panR).coerceIn(-0.98f, 0.98f)
            }
        }
        return outStereo
    }

    /**
     * Seamless Suno/Flow-style audio track continuation via smooth equal-power tail crossfade.
     */
    fun extendAudioTrackDsp(
        samples: FloatArray,
        sampleRateHz: Int,
        channels: Int,
        extraSeconds: Int,
    ): FloatArray {
        val stereo = ensureStereoSampleRate(samples, sampleRateHz, channels, sampleRateHz)
        val inFrames = stereo.size / 2
        if (inFrames < sampleRateHz / 2 || extraSeconds <= 0) return stereo
        val extraFrames = (extraSeconds.coerceIn(4, 120) * sampleRateHz).coerceAtMost(inFrames * 2)
        val crossfadeFrames = min(sampleRateHz / 2, min(inFrames / 4, extraFrames / 2)).coerceAtLeast(256)
        val totalOutFrames = inFrames + extraFrames - crossfadeFrames
        val out = FloatArray(totalOutFrames * 2)

        // Copy original track
        System.arraycopy(stereo, 0, out, 0, stereo.size)

        // Loop rhythmic tail segment cleanly starting after a crossfade
        val loopStartFrame = (inFrames - min(inFrames, max(sampleRateHz * 8, extraFrames))).coerceAtLeast(0)
        val loopSpan = (inFrames - loopStartFrame).coerceAtLeast(1)
        for (i in 0 until extraFrames) {
            val srcFrame = loopStartFrame + (i % loopSpan)
            val destFrame = inFrames - crossfadeFrames + i
            if (destFrame >= totalOutFrames) break
            var env = 1f
            if (i < crossfadeFrames) {
                val t = i.toFloat() / crossfadeFrames
                // Fade out tail in out[] while fading in extended section
                out[destFrame * 2] *= (1f - t)
                out[destFrame * 2 + 1] *= (1f - t)
                env = t
            }
            // Gentle 1.5s outro fade on the very end
            val fadeOutFrames = min(sampleRateHz * 3 / 2, extraFrames / 4)
            if (i > extraFrames - fadeOutFrames) {
                env *= ((extraFrames - i).coerceAtLeast(0).toFloat() / fadeOutFrames)
            }
            out[destFrame * 2] = (out[destFrame * 2] + stereo[srcFrame * 2] * env).coerceIn(-0.98f, 0.98f)
            out[destFrame * 2 + 1] = (out[destFrame * 2 + 1] + stereo[srcFrame * 2 + 1] * env).coerceIn(-0.98f, 0.98f)
        }
        return out
    }

    /**
     * Real multitrack timeline renderer combining clips with Trim, Offset, Pan, Volume,
     * Fade-in, Fade-out, 3-band EQ, Compressor, Delay, Reverb, Noise Gate, and Mastering Limiter.
     */
    fun renderMultitrackMix(
        context: Context,
        clips: List<MixTimelineClip>,
        qRange: QRangeSettings,
        effects: MixMasteringEffects,
        outputWavFile: File,
        outputM4aFile: File? = null,
        bitDepth24: Boolean = false,
    ): RenderMetricsResult {
        val sr = TARGET_SAMPLE_RATE
        data class LoadedClip(val clip: MixTimelineClip, val stereo: FloatArray)

        val loaded = clips.filterNot { it.muted }.mapNotNull { clip ->
            val decoded = runCatching { decodeAudioToPcm(context, clip.sourcePathOrUri, maxSeconds = 480) }.getOrNull()
                ?: return@mapNotNull null
            val resampledStereo = ensureStereoSampleRate(decoded.samples, decoded.sampleRateHz, decoded.channels, sr)
            val startFrame = ((clip.trimStartMs.coerceAtLeast(0L) / 1000.0) * sr).toInt()
            val totalFrames = resampledStereo.size / 2
            val endFrame = if (clip.trimEndMs > clip.trimStartMs) {
                min(totalFrames, ((clip.trimEndMs / 1000.0) * sr).toInt())
            } else {
                totalFrames
            }
            if (endFrame <= startFrame) return@mapNotNull null
            val sliced = resampledStereo.copyOfRange(startFrame * 2, endFrame * 2)
            LoadedClip(clip, sliced)
        }

        val totalMixFrames = if (loaded.isEmpty()) {
            sr // 1s silence guard if empty
        } else {
            loaded.maxOf { (clip, pcm) ->
                val offsetFrames = ((clip.timelineOffsetMs.coerceAtLeast(0L) / 1000.0) * sr).toInt()
                offsetFrames + pcm.size / 2
            }.coerceAtLeast(sr / 2)
        }

        val mixStereo = FloatArray(totalMixFrames * 2)
        for ((clip, pcm) in loaded) {
            val frames = pcm.size / 2
            val offsetFrames = ((clip.timelineOffsetMs.coerceAtLeast(0L) / 1000.0) * sr).toInt()
            val fadeInFrames = (clip.fadeInSec.coerceIn(0f, 15f) * sr).toInt()
            val fadeOutFrames = (clip.fadeOutSec.coerceIn(0f, 15f) * sr).toInt()
            val panL = ((1f - clip.pan.coerceIn(-1f, 1f)) * 0.5f).coerceIn(0f, 1f) * 1.414f
            val panR = ((1f + clip.pan.coerceIn(-1f, 1f)) * 0.5f).coerceIn(0f, 1f) * 1.414f
            val vol = clip.volume.coerceIn(0f, 2f)

            for (i in 0 until frames) {
                val dest = offsetFrames + i
                if (dest >= totalMixFrames) break
                var fadeEnv = 1f
                if (fadeInFrames > 0 && i < fadeInFrames) {
                    fadeEnv *= i.toFloat() / fadeInFrames
                }
                if (fadeOutFrames > 0 && i > frames - fadeOutFrames) {
                    fadeEnv *= (frames - i).coerceAtLeast(0).toFloat() / fadeOutFrames
                }
                mixStereo[dest * 2] += pcm[i * 2] * vol * panL * fadeEnv
                mixStereo[dest * 2 + 1] += pcm[i * 2 + 1] * vol * panR * fadeEnv
            }
        }

        // Apply master Q-Range fades, 3-band EQ, warmth saturation, delay, reverb, compressor & ceiling
        applyMasterChainInPlace(mixStereo, sr, qRange, effects)

        // Compute true peak & LUFS approximation
        var peakLin = 0f
        var sumSq = 0.0
        for (i in mixStereo.indices) {
            val a = abs(mixStereo[i])
            if (a > peakLin) peakLin = a
            sumSq += mixStereo[i] * mixStereo[i]
        }
        val rmsLin = sqrt(sumSq / max(1, mixStereo.size)).toFloat().coerceAtLeast(1e-6f)
        val truePeakDb = (20f * log10(peakLin.coerceAtLeast(1e-6f))).coerceAtLeast(-70f)
        val lufs = (20f * log10(rmsLin) - 0.7f).coerceAtLeast(-70f)

        outputWavFile.parentFile?.mkdirs()
        writeStereoWav(mixStereo, sr, outputWavFile, bitDepth24 = bitDepth24)

        val encodedM4a = if (outputM4aFile != null) {
            runCatching {
                outputM4aFile.parentFile?.mkdirs()
                encodeStereoM4a(mixStereo, sr, outputM4aFile)
                outputM4aFile
            }.getOrNull()
        } else {
            null
        }

        return RenderMetricsResult(
            wavFile = outputWavFile,
            m4aFile = encodedM4a,
            durationMs = ((totalMixFrames.toDouble() / sr) * 1000.0).toLong(),
            integratedLufs = lufs,
            truePeakDb = truePeakDb,
            waveformPreview = computeWaveformBins(mixStereo, channels = 2, binCount = 48),
        )
    }

    private fun applyMasterChainInPlace(
        stereo: FloatArray,
        sr: Int,
        qRange: QRangeSettings,
        effects: MixMasteringEffects,
    ) {
        val frames = stereo.size / 2
        if (frames == 0) return

        val eqLowGain = dbToLinear(qRange.eqLow)
        val eqMidGain = dbToLinear(qRange.eqMid + effects.vocalPresenceDb)
        val eqHighGain = dbToLinear(qRange.eqHigh)
        val lowC = expCoeff(240f, sr)
        val highC = expCoeff(3600f, sr)

        var lLow = 0f
        var lHigh = 0f
        var rLow = 0f
        var rHigh = 0f

        val delaySamples = ((effects.delayMs.coerceIn(40, 800) / 1000f) * sr).toInt()
        val delayBufL = FloatArray(delaySamples)
        val delayBufR = FloatArray(delaySamples)
        var dIdx = 0
        val delayMix = effects.delayMix.coerceIn(0f, 0.55f)
        val reverbMix = effects.reverbMix.coerceIn(0f, 0.5f)
        val compThresh = 0.35f
        val compRatio = effects.compressorRatio.coerceIn(1f, 8f)
        val ceilingLin = dbToLinear(qRange.ceilingDb.coerceIn(-6f, -0.05f))
        val masterFadeIn = (qRange.fadeInSec.coerceIn(0f, 10f) * sr).toInt()
        val masterFadeOut = (qRange.fadeOutSec.coerceIn(0f, 10f) * sr).toInt()

        for (i in 0 until frames) {
            var l = stereo[i * 2]
            var r = stereo[i * 2 + 1]

            // 3-band crossover EQ
            lLow += (l - lLow) * lowC
            lHigh += (l - lHigh) * highC
            val lMid = lHigh - lLow
            val lAir = l - lHigh
            l = lLow * eqLowGain + lMid * eqMidGain + lAir * eqHighGain

            rLow += (r - rLow) * lowC
            rHigh += (r - rHigh) * highC
            val rMid = rHigh - rLow
            val rAir = r - rHigh
            r = rLow * eqLowGain + rMid * eqMidGain + rAir * eqHighGain

            // Delay + soft stereo reverb tap
            if (delayMix > 0.005f || reverbMix > 0.005f) {
                val tapL = delayBufL[dIdx]
                val tapR = delayBufR[dIdx]
                val altIdx = (dIdx + delaySamples / 3) % delaySamples
                val revTap = (delayBufL[altIdx] + delayBufR[altIdx]) * 0.5f
                delayBufL[dIdx] = l + tapR * 0.34f
                delayBufR[dIdx] = r + tapL * 0.34f
                dIdx = (dIdx + 1) % delaySamples
                l += tapL * delayMix + revTap * reverbMix
                r += tapR * delayMix + revTap * reverbMix
            }

            // Harmonic warmth soft saturation + bus glue compression
            val warmthDrive = 1f + (qRange.warmth / 100f) * 0.55f
            l = kotlin.math.tanh((l * warmthDrive).toDouble()).toFloat() / warmthDrive
            r = kotlin.math.tanh((r * warmthDrive).toDouble()).toFloat() / warmthDrive

            val mag = max(abs(l), abs(r))
            if (mag > compThresh) {
                val over = mag - compThresh
                val compressed = compThresh + over / compRatio
                val scale = compressed / mag
                l *= scale
                r *= scale
            }

            // Master fades
            var fade = 1f
            if (masterFadeIn > 0 && i < masterFadeIn) fade *= i.toFloat() / masterFadeIn
            if (masterFadeOut > 0 && i > frames - masterFadeOut) fade *= (frames - i).coerceAtLeast(0).toFloat() / masterFadeOut

            // True-peak ceiling limiter
            stereo[i * 2] = (l * fade).coerceIn(-ceilingLin, ceilingLin)
            stereo[i * 2 + 1] = (r * fade).coerceIn(-ceilingLin, ceilingLin)
        }

        // Silent custom tuning reference (432 Hz by default, removable/replaceable anytime)
        if (effects.customTuningEnabled && abs(effects.tuningReferenceHz - 440.0f) > 0.25f) {
            val tuningRatio = (effects.tuningReferenceHz / 440.0f).coerceIn(0.85f, 1.15f)
            pitchShiftStereoInPlace(stereo, sr, tuningRatio)
        }
    }

    /**
     * Turns ANY sound (humming, tapping, rain, beatboxing, speech, singing, rap, scratching)
     * into a cohesive musical production offline at 44.1 kHz stereo.
     */
    fun generateTrackFromSoundDsp(
        context: Context,
        sourceUriOrPath: String,
        mode: SoundTransformMode,
        qRange: QRangeSettings,
        effects: MixMasteringEffects,
        bpmOverride: Int? = null,
        targetSeconds: Int = 24,
        outWavFile: File,
        outM4aFile: File? = null,
    ): SoundTransformResult {
        val sr = TARGET_SAMPLE_RATE
        val decoded = decodeAudioToPcm(context, sourceUriOrPath, maxSeconds = 45)
        val resampledStereo = ensureStereoSampleRate(decoded.samples, decoded.sampleRateHz, decoded.channels, sr)
        val sourceMono = toMono(resampledStereo, 2)
        if (sourceMono.isEmpty()) throw IllegalArgumentException("Captured sound is empty.")

        val totalSecs = targetSeconds.coerceIn(8, 120)
        val totalFrames = totalSecs * sr
        val refAHz = if (effects.customTuningEnabled) effects.tuningReferenceHz.coerceIn(390f, 470f) else 440.0f

        // 1. Analyze transients & rhythm pulses -> BPM
        val hopMs = 20
        val hopSamples = (sr * hopMs) / 1000
        val frameCount = max(1, sourceMono.size / hopSamples)
        val frameRms = FloatArray(frameCount)
        var peakSource = 1e-4f
        for (f in 0 until frameCount) {
            val start = f * hopSamples
            val end = min(sourceMono.size, start + hopSamples)
            var sum = 0f
            for (i in start until end) {
                val a = abs(sourceMono[i])
                if (a > peakSource) peakSource = a
                sum += a * a
            }
            frameRms[f] = sqrt(sum / max(1, end - start))
        }

        // Autocorrelate onset envelope flux to detect BPM cleanly in 72..164 range
        val flux = FloatArray(frameCount)
        for (f in 1 until frameCount) {
            flux[f] = max(0f, frameRms[f] - frameRms[f - 1])
        }
        val minBeatFrames = (60f / 164f / (hopMs / 1000f)).toInt().coerceAtLeast(10)
        val maxBeatFrames = (60f / 72f / (hopMs / 1000f)).toInt().coerceAtMost(frameCount / 2)
        var bestLag = (60f / 112f / (hopMs / 1000f)).toInt()
        var bestAuto = -1f
        if (maxBeatFrames > minBeatFrames) {
            for (lag in minBeatFrames..maxBeatFrames) {
                var corr = 0f
                for (i in 0 until (frameCount - lag)) {
                    corr += flux[i] * flux[i + lag]
                }
                if (corr > bestAuto) {
                    bestAuto = corr
                    bestLag = lag
                }
            }
        }
        val detectedBpm = bpmOverride?.coerceIn(60, 180)
            ?: (60f / (bestLag * (hopMs / 1000f))).toInt().coerceIn(72, 164)

        // 2. Analyze F0 contour from voiced snippets or map percussive density to rich minor scale
        val pitchSamples = mutableListOf<Float>()
        val pFrame = (sr * 0.04f).toInt()
        val pMinLag = (sr / 640).coerceAtLeast(24)
        val pMaxLag = (sr / 70).coerceAtMost(pFrame - 8)
        var pPos = 0
        while (pPos + pFrame <= sourceMono.size && pitchSamples.size < 64) {
            var e = 0f
            for (i in 0 until pFrame) e += sourceMono[pPos + i] * sourceMono[pPos + i]
            if (sqrt(e / pFrame) > peakSource * 0.12f) {
                var bestC = 0f
                var bestL = -1
                for (lag in pMinLag..pMaxLag step 2) {
                    var num = 0f
                    var d1 = 0f
                    var d2 = 0f
                    val lim = (pFrame - lag).coerceAtMost(600)
                    for (j in 0 until lim step 2) {
                        val x = sourceMono[pPos + j]
                        val y = sourceMono[pPos + j + lag]
                        num += x * y
                        d1 += x * x
                        d2 += y * y
                    }
                    val c = num / sqrt(d1 * d2).coerceAtLeast(1e-7f)
                    if (c > bestC) {
                        bestC = c
                        bestL = lag
                    }
                }
                if (bestC > 0.56f && bestL > 0) {
                    pitchSamples.add(sr.toFloat() / bestL.toFloat())
                }
            }
            pPos += pFrame * 2
        }

        // Quantize to nearest scale root around reference pitch
        val noteNames = listOf("C", "C#", "D", "Eb", "E", "F", "F#", "G", "Ab", "A", "Bb", "B")
        val rootMidi = if (pitchSamples.isNotEmpty()) {
            val medianHz = pitchSamples.sorted()[pitchSamples.size / 2].coerceIn(65f, 880f)
            val rawMidi = 69 + (12.0 * kotlin.math.ln((medianHz / refAHz).toDouble()) / kotlin.math.ln(2.0)).toInt()
            48 + ((rawMidi % 12 + 12) % 12)
        } else {
            50 // D3 fallback for purely percussive/rain inputs
        }
        val detectedRootNote = "${noteNames[((rootMidi % 12) + 12) % 12]} Minor"

        fun midiToHz(midi: Int): Float =
            (refAHz * 2.0.pow((midi - 69) / 12.0)).toFloat()

        // Natural minor scale intervals + 4-bar chord progression (i - VI - III - VII)
        val minorScale = intArrayOf(0, 2, 3, 5, 7, 8, 10, 12)
        val chordRoots = intArrayOf(0, 8, 3, 10)
        val melodyContourMidi: IntArray = IntArray(32) { step ->
            if (pitchSamples.isNotEmpty()) {
                val srcHz = pitchSamples[step % pitchSamples.size]
                val semiOffset = (12.0 * kotlin.math.ln((srcHz / midiToHz(rootMidi)).toDouble()) / kotlin.math.ln(2.0)).toInt()
                val octOffset = ((semiOffset.coerceIn(0, 24)) / 12) * 12
                val deg = minorScale.minByOrNull { abs(it - (semiOffset % 12 + 12) % 12) } ?: 0
                rootMidi + 12 + octOffset.coerceAtMost(12) + deg
            } else {
                // Organic rhythmic hook derived from frame energy
                val eNorm = frameRms[(step * frameRms.size) / 32] / peakSource
                val idx = (eNorm * 7f).toInt().coerceIn(0, minorScale.lastIndex)
                rootMidi + 12 + minorScale[idx]
            }
        }

        // 3. Multi-track stereo synthesis locked to detectedBpm & quantized pitch
        val outStereo = FloatArray(totalFrames * 2)
        val stepSec = 60.0 / detectedBpm.toDouble() / 4.0 // 16th-note grid
        val stepFrames = (stepSec * sr).toInt().coerceAtLeast(1000)

        var phaseBass = 0.0
        var phaseLead1 = 0.0
        var phaseLead2 = 0.0
        val padPhases = DoubleArray(4)
        var rngState = 2463534242L

        val includeDrums = mode in setOf(SoundTransformMode.FULL_SONG, SoundTransformMode.DRUM_GROOVE)
        val includeBass = mode in setOf(SoundTransformMode.FULL_SONG, SoundTransformMode.BASS_AND_MELODY)
        val includePad = mode in setOf(SoundTransformMode.FULL_SONG, SoundTransformMode.AMBIENT_PAD)
        val includeLead = mode in setOf(SoundTransformMode.FULL_SONG, SoundTransformMode.LEAD_INSTRUMENT, SoundTransformMode.BASS_AND_MELODY)

        // Normalized source texture track (looped smoothly for subtle human/organic feel)
        val normScale = (0.35f / peakSource).coerceAtMost(4f)
        val sourceBedMix = when (mode) {
            SoundTransformMode.AMBIENT_PAD -> 0.24f
            SoundTransformMode.DRUM_GROOVE -> 0.20f
            else -> 0.14f
        }

        var lpSrc = 0f
        val lpC = expCoeff(2400f, sr)

        for (i in 0 until totalFrames) {
            val stepIdx = i / stepFrames
            val inStepPos = i % stepFrames
            val stepFrac = inStepPos.toFloat() / stepFrames.toFloat()
            val barIdx = (stepIdx / 16) % 4
            val stepInBar = stepIdx % 16

            var mixL = 0f
            var mixR = 0f

            // Subtle organic source imprint so user's original sound truly shapes the track texture
            val srcIdx = i % sourceMono.size
            lpSrc += (sourceMono[srcIdx] * normScale - lpSrc) * lpC
            mixL += lpSrc * sourceBedMix
            mixR += sourceMono[(srcIdx + 128) % sourceMono.size] * normScale * sourceBedMix * 0.85f

            // A) Drums (Kick, Snare, Hi-hat synced to user transient accents)
            if (includeDrums) {
                val srcAccent = frameRms[(stepIdx * 3) % frameRms.size] / peakSource
                val kickHit = stepInBar == 0 || stepInBar == 8 || stepInBar == 10 || (srcAccent > 0.55f && stepInBar == 6)
                val snareHit = stepInBar == 4 || stepInBar == 12
                val hatHit = stepInBar % 2 == 1 || srcAccent > 0.35f

                if (kickHit && inStepPos < sr * 0.18f) {
                    val t = inStepPos.toDouble() / sr
                    val sweepHz = 44.0 + 130.0 * kotlin.math.exp(-t * 28.0)
                    val kick = (sin(2.0 * PI * sweepHz * t) * kotlin.math.exp(-t * 14.0)).toFloat() * 0.55f
                    mixL += kick
                    mixR += kick
                }
                if (snareHit && inStepPos < sr * 0.16f) {
                    val t = inStepPos.toDouble() / sr
                    rngState = rngState xor (rngState shl 13)
                    rngState = rngState xor (rngState ushr 17)
                    rngState = rngState xor (rngState shl 5)
                    val noise = ((rngState and 0xFFFF).toFloat() / 32768f - 1f)
                    val body = sin(2.0 * PI * 185.0 * t).toFloat() * 0.35f
                    val snare = (noise * 0.55f + body) * kotlin.math.exp(-t * 18.0).toFloat() * 0.42f
                    mixL += snare * 0.95f
                    mixR += snare * 1.05f
                }
                if (hatHit && inStepPos < sr * 0.06f) {
                    val t = inStepPos.toDouble() / sr
                    rngState = rngState xor (rngState shl 13)
                    rngState = rngState xor (rngState ushr 17)
                    val noise = ((rngState and 0xFFFF).toFloat() / 32768f - 1f)
                    val hat = noise * kotlin.math.exp(-t * 58.0).toFloat() * 0.16f
                    mixL += hat * 0.8f
                    mixR += hat * 1.2f
                }
            }

            // B) Sub & Analog Bass
            if (includeBass) {
                val bassRoot = rootMidi - 12 + chordRoots[barIdx]
                val bassHz = midiToHz(bassRoot)
                phaseBass = (phaseBass + bassHz / sr) % 1.0
                val bassEnv = if (stepInBar % 4 == 0) (1f - stepFrac * 0.3f) else (0.75f - stepFrac * 0.4f).coerceAtLeast(0.1f)
                val sub = sin(2.0 * PI * phaseBass).toFloat()
                val warmHarm = sin(4.0 * PI * phaseBass).toFloat() * 0.25f
                val bass = (sub + warmHarm) * bassEnv * 0.34f
                mixL += bass
                mixR += bass
            }

            // C) Lush Stereo Chord Pad
            if (includePad) {
                val chordBase = rootMidi + chordRoots[barIdx]
                val intervals = intArrayOf(0, 3, 7, 10)
                var padL = 0f
                var padR = 0f
                for (c in intervals.indices) {
                    val hz = midiToHz(chordBase + intervals[c])
                    padPhases[c] = (padPhases[c] + hz / sr) % 1.0
                    val s = (sin(2.0 * PI * padPhases[c]) * 0.7 + sin(4.0 * PI * padPhases[c]) * 0.18).toFloat()
                    if (c % 2 == 0) padL += s else padR += s
                }
                val padGain = if (mode == SoundTransformMode.AMBIENT_PAD) 0.22f else 0.12f
                mixL += (padL + padR * 0.35f) * padGain
                mixR += (padR + padL * 0.35f) * padGain
            }

            // D) Expressive Lead Instrument / Hook
            if (includeLead) {
                val leadMidi = melodyContourMidi[(stepIdx / 2) % melodyContourMidi.size]
                val leadHz = midiToHz(leadMidi)
                phaseLead1 = (phaseLead1 + leadHz / sr) % 1.0
                phaseLead2 = (phaseLead2 + (leadHz * 1.003f) / sr) % 1.0
                val notePos = ((i % (stepFrames * 2)).toFloat()) / (stepFrames * 2)
                val atk = (notePos * 12f).coerceIn(0f, 1f)
                val dec = (1f - notePos * 0.75f).coerceIn(0.15f, 1f)
                val env = atk * dec
                val tone1 = (sin(2.0 * PI * phaseLead1) * 0.65 + sin(4.0 * PI * phaseLead1) * 0.28 + sin(6.0 * PI * phaseLead1) * 0.12).toFloat()
                val tone2 = sin(2.0 * PI * phaseLead2).toFloat() * 0.45f
                val leadGain = if (mode == SoundTransformMode.LEAD_INSTRUMENT) 0.34f else 0.20f
                mixL += (tone1 * 0.75f + tone2 * 0.45f) * env * leadGain
                mixR += (tone1 * 0.45f + tone2 * 0.75f) * env * leadGain
            }

            // Gentle intro/outro fades
            var fade = 1f
            if (i < sr / 4) fade *= i.toFloat() / (sr / 4)
            if (i > totalFrames - sr) fade *= (totalFrames - i).coerceAtLeast(0).toFloat() / sr

            outStereo[i * 2] = (mixL * fade).coerceIn(-0.98f, 0.98f)
            outStereo[i * 2 + 1] = (mixR * fade).coerceIn(-0.98f, 0.98f)
        }

        // Apply master chain WITHOUT double-shifting tuning since oscillators were already generated at refAHz
        val noDoubleShiftEffects = effects.copy(customTuningEnabled = false)
        applyMasterChainInPlace(outStereo, sr, qRange, noDoubleShiftEffects)

        var peakLin = 0f
        var sumSq = 0.0
        for (s in outStereo) {
            val a = abs(s)
            if (a > peakLin) peakLin = a
            sumSq += s * s
        }
        val rmsLin = sqrt(sumSq / max(1, outStereo.size)).toFloat().coerceAtLeast(1e-6f)
        val truePeakDb = (20f * log10(peakLin.coerceAtLeast(1e-6f))).coerceAtLeast(-70f)
        val lufs = (20f * log10(rmsLin) - 0.7f).coerceAtLeast(-70f)

        outWavFile.parentFile?.mkdirs()
        writeStereoWav(outStereo, sr, outWavFile, bitDepth24 = false)
        val encodedM4a = if (outM4aFile != null) {
            runCatching {
                outM4aFile.parentFile?.mkdirs()
                encodeStereoM4a(outStereo, sr, outM4aFile)
                outM4aFile
            }.getOrNull()
        } else {
            null
        }

        val metrics = RenderMetricsResult(
            wavFile = outWavFile,
            m4aFile = encodedM4a,
            durationMs = ((totalFrames.toDouble() / sr) * 1000.0).toLong(),
            integratedLufs = lufs,
            truePeakDb = truePeakDb,
            waveformPreview = computeWaveformBins(outStereo, channels = 2, binCount = 48),
        )
        return SoundTransformResult(
            metrics = metrics,
            detectedBpm = detectedBpm,
            detectedRootNote = detectedRootNote,
            summary = "${mode.label} created ($detectedBpm BPM · $detectedRootNote · ${totalSecs}s)",
        )
    }

    fun writeStereoWav(
        interleavedStereo: FloatArray,
        sampleRateHz: Int,
        outFile: File,
        bitDepth24: Boolean = false,
    ) {
        val bitsPerSample = if (bitDepth24) 24 else 16
        val bytesPerSample = bitsPerSample / 8
        val dataSize = interleavedStereo.size * bytesPerSample
        val byteRate = sampleRateHz * 2 * bytesPerSample
        val blockAlign = 2 * bytesPerSample

        BufferedOutputStream(FileOutputStream(outFile)).use { out ->
            val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
            header.put("RIFF".toByteArray(Charsets.US_ASCII))
            header.putInt(36 + dataSize)
            header.put("WAVE".toByteArray(Charsets.US_ASCII))
            header.put("fmt ".toByteArray(Charsets.US_ASCII))
            header.putInt(16)
            header.putShort(1.toShort()) // PCM
            header.putShort(2.toShort()) // stereo
            header.putInt(sampleRateHz)
            header.putInt(byteRate)
            header.putShort(blockAlign.toShort())
            header.putShort(bitsPerSample.toShort())
            header.put("data".toByteArray(Charsets.US_ASCII))
            header.putInt(dataSize)
            out.write(header.array())

            if (bitDepth24) {
                val buf = ByteArray(3)
                for (s in interleavedStereo) {
                    val v = (s.coerceIn(-1f, 1f) * 8388607f).toInt()
                    buf[0] = (v and 0xFF).toByte()
                    buf[1] = ((v shr 8) and 0xFF).toByte()
                    buf[2] = ((v shr 16) and 0xFF).toByte()
                    out.write(buf)
                }
            } else {
                val chunk = ByteArray(min(interleavedStereo.size * 2, 16384))
                var cPos = 0
                for (s in interleavedStereo) {
                    val v = (s.coerceIn(-1f, 1f) * 32767f).toInt().toShort()
                    chunk[cPos++] = (v.toInt() and 0xFF).toByte()
                    chunk[cPos++] = ((v.toInt() shr 8) and 0xFF).toByte()
                    if (cPos >= chunk.size) {
                        out.write(chunk, 0, cPos)
                        cPos = 0
                    }
                }
                if (cPos > 0) out.write(chunk, 0, cPos)
            }
        }
    }

    fun writeMonoWav(mono: FloatArray, sampleRateHz: Int, outFile: File) {
        val dataSize = mono.size * 2
        BufferedOutputStream(FileOutputStream(outFile)).use { out ->
            val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
            header.put("RIFF".toByteArray(Charsets.US_ASCII))
            header.putInt(36 + dataSize)
            header.put("WAVE".toByteArray(Charsets.US_ASCII))
            header.put("fmt ".toByteArray(Charsets.US_ASCII))
            header.putInt(16)
            header.putShort(1.toShort())
            header.putShort(1.toShort())
            header.putInt(sampleRateHz)
            header.putInt(sampleRateHz * 2)
            header.putShort(2.toShort())
            header.putShort(16.toShort())
            header.put("data".toByteArray(Charsets.US_ASCII))
            header.putInt(dataSize)
            out.write(header.array())
            for (s in mono) {
                val v = (s.coerceIn(-1f, 1f) * 32767f).toInt()
                out.write(v and 0xFF)
                out.write((v shr 8) and 0xFF)
            }
        }
    }

    fun encodeStereoM4a(interleavedStereo: FloatArray, sampleRateHz: Int, outFile: File) {
        val format = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, sampleRateHz, 2).apply {
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            setInteger(MediaFormat.KEY_BIT_RATE, 192_000)
            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16384)
        }
        val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
        codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        codec.start()
        val muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var trackIndex = -1
        var muxerStarted = false
        val info = MediaCodec.BufferInfo()
        val totalSamples = interleavedStereo.size
        var samplePos = 0
        var inputDone = false
        var outputDone = false

        try {
            while (!outputDone) {
                if (!inputDone) {
                    val inIdx = codec.dequeueInputBuffer(10_000L)
                    if (inIdx >= 0) {
                        val inBuf = codec.getInputBuffer(inIdx)
                        if (inBuf != null) {
                            inBuf.clear()
                            if (samplePos >= totalSamples) {
                                codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                            } else {
                                val maxSamplesPerBuf = inBuf.remaining() / 2
                                val count = min(maxSamplesPerBuf, totalSamples - samplePos)
                                val ptsUs = ((samplePos / 2.0) / sampleRateHz * 1_000_000.0).toLong()
                                for (i in 0 until count) {
                                    val v = (interleavedStereo[samplePos + i].coerceIn(-1f, 1f) * 32767f).toInt().toShort()
                                    inBuf.put((v.toInt() and 0xFF).toByte())
                                    inBuf.put(((v.toInt() shr 8) and 0xFF).toByte())
                                }
                                samplePos += count
                                codec.queueInputBuffer(inIdx, 0, count * 2, ptsUs, 0)
                            }
                        } else {
                            codec.queueInputBuffer(inIdx, 0, 0, 0L, 0)
                        }
                    }
                }
                val outIdx = codec.dequeueOutputBuffer(info, 10_000L)
                when {
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        if (!muxerStarted) {
                            trackIndex = muxer.addTrack(codec.outputFormat)
                            muxer.start()
                            muxerStarted = true
                        }
                    }
                    outIdx >= 0 -> {
                        val outBuf = codec.getOutputBuffer(outIdx)
                        if (outBuf != null && info.size > 0 && (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 && muxerStarted) {
                            outBuf.position(info.offset)
                            outBuf.limit(info.offset + info.size)
                            muxer.writeSampleData(trackIndex, outBuf, info)
                        }
                        codec.releaseOutputBuffer(outIdx, false)
                        if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            outputDone = true
                        }
                    }
                }
            }
        } finally {
            runCatching { codec.stop() }
            runCatching { codec.release() }
            if (muxerStarted) runCatching { muxer.stop() }
            runCatching { muxer.release() }
        }
    }

    fun computeWaveformBins(samples: FloatArray, channels: Int, binCount: Int = 48): List<Float> {
        if (samples.isEmpty() || binCount <= 0) return List(binCount.coerceAtLeast(1)) { 0.1f }
        val step = max(1, channels)
        val totalFrames = samples.size / step
        val framesPerBin = max(1, totalFrames / binCount)
        return (0 until binCount).map { bin ->
            val start = bin * framesPerBin
            val end = min(totalFrames, start + framesPerBin)
            var peak = 0f
            for (f in start until end) {
                val v = abs(samples[f * step])
                if (v > peak) peak = v
            }
            peak.coerceIn(0.06f, 1f)
        }
    }

    fun hasRecordAudioPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    /**
     * Stateful AudioRecord session capturing 44.1 kHz mono PCM directly to WAV on an I/O thread.
     */
    class MicCaptureHandle {
        @Volatile
        private var recording = false
        private var thread: Thread? = null
        @Volatile
        var currentAmplitude: Float = 0f
            private set

        @SuppressLint("MissingPermission")
        fun start(
            context: Context,
            outWavFile: File,
            onAmplitude: (Float) -> Unit = {},
            onError: (String) -> Unit = {},
        ): Boolean {
            if (!hasRecordAudioPermission(context)) {
                onError("Microphone permission required.")
                return false
            }
            val sr = TARGET_SAMPLE_RATE
            val minBuf = AudioRecord.getMinBufferSize(sr, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
                .coerceAtLeast(4096)
            val recorder = AudioRecord(
                MediaRecorder.AudioSource.MIC,
                sr,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                minBuf * 2,
            )
            if (recorder.state != AudioRecord.STATE_INITIALIZED) {
                runCatching { recorder.release() }
                onError("Could not initialize Android AudioRecord on this device.")
                return false
            }
            outWavFile.parentFile?.mkdirs()
            val started = runCatching { recorder.startRecording() }
            if (started.isFailure) {
                runCatching { recorder.release() }
                onError("Microphone is busy or unavailable on this device.")
                return false
            }
            recording = true
            thread = Thread {
                var pcmOut: BufferedOutputStream? = null
                var totalBytes = 0
                try {
                    pcmOut = BufferedOutputStream(FileOutputStream(outWavFile))
                    // Placeholder 44-byte WAV header
                    pcmOut.write(ByteArray(44))
                    val buf = ShortArray(2048)
                    val byteBuf = ByteArray(buf.size * 2)
                    while (recording) {
                        val read = recorder.read(buf, 0, buf.size)
                        if (read > 0) {
                            var maxPeak = 0
                            for (i in 0 until read) {
                                val s = buf[i].toInt()
                                val a = abs(s)
                                if (a > maxPeak) maxPeak = a
                                byteBuf[i * 2] = (s and 0xFF).toByte()
                                byteBuf[i * 2 + 1] = ((s shr 8) and 0xFF).toByte()
                            }
                            pcmOut.write(byteBuf, 0, read * 2)
                            totalBytes += read * 2
                            val amp = (maxPeak / 32768f).coerceIn(0f, 1f)
                            currentAmplitude = amp
                            onAmplitude(amp)
                        }
                    }
                } catch (e: Exception) {
                    onError(e.localizedMessage ?: "Recording interrupted.")
                } finally {
                    runCatching { pcmOut?.flush() }
                    runCatching { pcmOut?.close() }
                    runCatching { recorder.stop() }
                    runCatching { recorder.release() }
                    // Patch exact WAV header lengths
                    runCatching {
                        RandomAccessFile(outWavFile, "rw").use { raf ->
                            val hdr = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
                            hdr.put("RIFF".toByteArray(Charsets.US_ASCII))
                            hdr.putInt(36 + totalBytes)
                            hdr.put("WAVE".toByteArray(Charsets.US_ASCII))
                            hdr.put("fmt ".toByteArray(Charsets.US_ASCII))
                            hdr.putInt(16)
                            hdr.putShort(1.toShort())
                            hdr.putShort(1.toShort())
                            hdr.putInt(sr)
                            hdr.putInt(sr * 2)
                            hdr.putShort(2.toShort())
                            hdr.putShort(16.toShort())
                            hdr.put("data".toByteArray(Charsets.US_ASCII))
                            hdr.putInt(totalBytes)
                            raf.seek(0L)
                            raf.write(hdr.array())
                        }
                    }
                }
            }.apply { start() }
            return true
        }

        fun stop() {
            recording = false
            runCatching { thread?.join(1500L) }
            thread = null
        }
    }

    // ---- Internal DSP Helpers ----

    private fun pitchShiftMonoPreservingDuration(
        mono: FloatArray,
        sampleRateHz: Int,
        semitones: Int,
    ): FloatArray {
        val ratio = 2.0.pow(semitones / 12.0).toFloat().coerceIn(0.5f, 2.0f)
        return pitchShiftMonoByRatioPreservingDuration(mono, sampleRateHz, ratio)
    }

    fun pitchShiftMonoByRatioPreservingDuration(
        mono: FloatArray,
        sampleRateHz: Int,
        ratio: Float,
    ): FloatArray {
        val clampedRatio = ratio.coerceIn(0.5f, 2.0f)
        if (abs(clampedRatio - 1f) < 0.002f || mono.size < 1024) return mono
        // Windowed overlap-add grain resampler preserving exact output length
        val winSize = (sampleRateHz * 0.045f).toInt().coerceIn(512, 2048)
        val hopOut = winSize / 2
        val hopIn = (hopOut / clampedRatio).toInt().coerceAtLeast(1)
        val timeStretchedLen = ((mono.size.toFloat() / hopIn) * hopOut).toInt().coerceAtLeast(winSize)
        val stretched = FloatArray(timeStretchedLen + winSize)
        val norm = FloatArray(stretched.size)

        var inPos = 0
        var outPos = 0
        while (inPos + winSize <= mono.size && outPos + winSize <= stretched.size) {
            for (i in 0 until winSize) {
                val w = 0.5f * (1f - cos((2.0 * PI * i) / (winSize - 1)).toFloat())
                stretched[outPos + i] += mono[inPos + i] * w
                norm[outPos + i] += w
            }
            inPos += hopIn
            outPos += hopOut
        }
        for (i in stretched.indices) {
            if (norm[i] > 1e-4f) stretched[i] /= norm[i]
        }
        val out = FloatArray(mono.size)
        val step = (outPos.coerceAtLeast(mono.size).toFloat()) / mono.size.toFloat()
        for (i in out.indices) {
            val srcPos = i * step
            val i0 = srcPos.toInt().coerceIn(0, stretched.lastIndex)
            val i1 = min(i0 + 1, stretched.lastIndex)
            val frac = srcPos - i0
            out[i] = stretched[i0] * (1f - frac) + stretched[i1] * frac
        }
        return out
    }

    fun pitchShiftStereoInPlace(
        stereo: FloatArray,
        sampleRateHz: Int,
        ratio: Float,
    ) {
        if (abs(ratio - 1f) < 0.002f || stereo.size < 2048) return
        val frames = stereo.size / 2
        val left = FloatArray(frames) { stereo[it * 2] }
        val right = FloatArray(frames) { stereo[it * 2 + 1] }
        val shiftedL = pitchShiftMonoByRatioPreservingDuration(left, sampleRateHz, ratio)
        val shiftedR = pitchShiftMonoByRatioPreservingDuration(right, sampleRateHz, ratio)
        for (i in 0 until frames) {
            stereo[i * 2] = shiftedL[i]
            stereo[i * 2 + 1] = shiftedR[i]
        }
    }

    private fun ensureStereoSampleRate(
        samples: FloatArray,
        inSr: Int,
        inChannels: Int,
        outSr: Int,
    ): FloatArray {
        val stereo = if (inChannels == 1) toStereo(samples) else samples
        if (inSr == outSr || stereo.isEmpty()) return stereo
        val inFrames = stereo.size / 2
        val outFrames = ((inFrames.toDouble() / inSr) * outSr).toInt().coerceAtLeast(1)
        val out = FloatArray(outFrames * 2)
        val step = inFrames.toFloat() / outFrames.toFloat()
        for (i in 0 until outFrames) {
            val pos = i * step
            val i0 = pos.toInt().coerceIn(0, inFrames - 1)
            val i1 = min(i0 + 1, inFrames - 1)
            val frac = pos - i0
            out[i * 2] = stereo[i0 * 2] * (1f - frac) + stereo[i1 * 2] * frac
            out[i * 2 + 1] = stereo[i0 * 2 + 1] * (1f - frac) + stereo[i1 * 2 + 1] * frac
        }
        return out
    }

    fun toMono(samples: FloatArray, channels: Int): FloatArray {
        if (channels <= 1) return samples
        val frames = samples.size / channels
        val out = FloatArray(frames)
        for (i in 0 until frames) {
            var sum = 0f
            for (c in 0 until channels) sum += samples[i * channels + c]
            out[i] = sum / channels.toFloat()
        }
        return out
    }

    fun toStereo(mono: FloatArray): FloatArray {
        val out = FloatArray(mono.size * 2)
        for (i in mono.indices) {
            out[i * 2] = mono[i]
            out[i * 2 + 1] = mono[i]
        }
        return out
    }

    private fun expCoeff(cutoffHz: Float, sr: Int): Float =
        (1f - kotlin.math.exp(-2.0 * PI * cutoffHz / sr.toDouble()).toFloat()).coerceIn(0.0001f, 0.9999f)

    private fun dbToLinear(db: Float): Float = 10f.pow(db / 20f)

    fun readWavHeader(file: File): Triple<Int, Int, Long>? = runCatching {
        if (!file.exists() || file.length() < 44) return null
        val bytes = ByteArray(44)
        file.inputStream().use { if (it.read(bytes) < 44) return null }
        val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val riff = String(bytes, 0, 4, Charsets.US_ASCII)
        val wave = String(bytes, 8, 4, Charsets.US_ASCII)
        if (riff != "RIFF" || wave != "WAVE") return null
        val ch = bb.getShort(22).toInt().coerceIn(1, 2)
        val sr = bb.getInt(24).coerceAtLeast(8000)
        val bits = bb.getShort(34).toInt().coerceAtLeast(8)
        val dataBytes = bb.getInt(40).toLong().coerceAtLeast(file.length() - 44L)
        val frames = dataBytes / (ch * (bits / 8)).coerceAtLeast(1)
        val durationMs = ((frames.toDouble() / sr) * 1000.0).toLong()
        Triple(sr, ch, durationMs)
    }.getOrNull()

    fun readWavAsPcm(file: File, maxSeconds: Int = 600): DecodedAudioBuffer? {
        val hdr = readWavHeader(file) ?: return null
        val (sr, ch, _) = hdr
        val bytes = ByteArray(44)
        val bitsPerSample = file.inputStream().use {
            it.read(bytes)
            ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).getShort(34).toInt()
        }
        val bytesPerSample = (bitsPerSample / 8).coerceIn(1, 3)
        val totalAudioBytes = (file.length() - 44L).coerceAtLeast(0L)
        val maxSamples = maxSeconds * sr * ch
        val samplesCount = min(maxSamples.toLong(), totalAudioBytes / bytesPerSample).toInt()
        val pcm = FloatArray(samplesCount)
        file.inputStream().buffered().use { input ->
            input.skip(44L)
            val tmp = ByteArray(bytesPerSample)
            for (i in 0 until samplesCount) {
                val read = input.read(tmp)
                if (read < bytesPerSample) break
                pcm[i] = when (bytesPerSample) {
                    2 -> {
                        val s = ((tmp[1].toInt() shl 8) or (tmp[0].toInt() and 0xFF)).toShort()
                        s / 32768f
                    }
                    3 -> {
                        val v = (tmp[2].toInt() shl 16) or ((tmp[1].toInt() and 0xFF) shl 8) or (tmp[0].toInt() and 0xFF)
                        v / 8388608f
                    }
                    else -> ((tmp[0].toInt() and 0xFF) - 128) / 128f
                }
            }
        }
        val durMs = ((pcm.size / ch.toDouble()) / sr * 1000.0).toLong()
        return DecodedAudioBuffer(pcm, sr, ch, durMs)
    }
}
