package com.littleredbigstudio.audio

import android.media.audiofx.Visualizer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin

data class BeatEnergyState(
    val beatPulse: Float = 0f,     // 0..1 sharp transient on every kick/downbeat
    val bass: Float = 0.15f,       // 0..1 low-end energy
    val mid: Float = 0.15f,        // 0..1 vocal/mid energy
    val high: Float = 0.10f,       // 0..1 air/hi-hat energy
    val bpm: Int = 120,
    val beatIndex: Int = 0,        // increments on every beat
    val isLiveAudio: Boolean = false,
    val isClockRunning: Boolean = true,
    val sourceLabel: String = "BPM CLOCK",
)

/**
 * Unified beat & energy engine powering beat-synced living rooms, chandeliers,
 * equalizer bars, Q-Range halo glow, and Buddy's rhythmic bobbing.
 * Uses real Android Visualizer FFT when bound to an audio session (with RECORD_AUDIO),
 * otherwise falls back transparently to a smooth user-tunable BPM studio clock.
 */
object BeatEnergyEngine {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val _state = MutableStateFlow(BeatEnergyState())
    val state: StateFlow<BeatEnergyState> = _state.asStateFlow()

    private var clockJob: Job? = null
    private var visualizer: Visualizer? = null
    private var lastLiveSampleMs: Long = 0L
    private val tapTimestamps = ArrayDeque<Long>()

    @Volatile
    private var targetBpm: Int = 120

    @Volatile
    private var clockEnabled: Boolean = true

    init {
        startClockLoop()
    }

    fun setBpm(bpm: Int) {
        targetBpm = bpm.coerceIn(55, 200)
        _state.value = _state.value.copy(bpm = targetBpm)
    }

    fun setClockRunning(running: Boolean) {
        clockEnabled = running
        _state.value = _state.value.copy(isClockRunning = running)
    }

    /** Computes live BPM from repeated human taps (resets after 2.4s pause). */
    fun tapTempo(): Int {
        val now = System.currentTimeMillis()
        if (tapTimestamps.isNotEmpty() && now - tapTimestamps.last() > 2400L) {
            tapTimestamps.clear()
        }
        tapTimestamps.addLast(now)
        while (tapTimestamps.size > 6) tapTimestamps.removeFirst()

        if (tapTimestamps.size >= 2) {
            val diffs = tapTimestamps.zipWithNext { a, b -> (b - a).coerceAtLeast(150L) }
            val avgMs = diffs.average()
            val computed = (60000.0 / avgMs).toInt().coerceIn(55, 200)
            setBpm(computed)
        }
        return targetBpm
    }

    /** Attaches real FFT audio analysis to a MediaPlayer audioSessionId when permitted. */
    fun attachAudioSession(audioSessionId: Int) {
        detachAudioSession()
        if (audioSessionId <= 0) return
        runCatching {
            val viz = Visualizer(audioSessionId).apply {
                captureSize = Visualizer.getCaptureSizeRange()[1].coerceAtMost(256)
                setDataCaptureListener(
                    object : Visualizer.OnDataCaptureListener {
                        override fun onWaveFormDataCapture(v: Visualizer?, waveform: ByteArray?, samplingRate: Int) {}
                        override fun onFftDataCapture(v: Visualizer?, fft: ByteArray?, samplingRate: Int) {
                            if (fft == null || fft.size < 16) return
                            lastLiveSampleMs = System.currentTimeMillis()
                            val n = fft.size / 2
                            var bassSum = 0f
                            var midSum = 0f
                            var highSum = 0f
                            for (i in 1 until n) {
                                val mag = hypot(fft[i * 2].toFloat(), fft[i * 2 + 1].toFloat()) / 128f
                                when {
                                    i <= n * 0.14f -> bassSum += mag
                                    i <= n * 0.52f -> midSum += mag
                                    else -> highSum += mag
                                }
                            }
                            val bass = (bassSum / max(1f, n * 0.14f) * 2.1f).coerceIn(0f, 1f)
                            val mid = (midSum / max(1f, n * 0.38f) * 2.4f).coerceIn(0f, 1f)
                            val high = (highSum / max(1f, n * 0.48f) * 2.8f).coerceIn(0f, 1f)
                            val prev = _state.value
                            val beatSpike = if (bass > prev.bass + 0.18f && bass > 0.42f) 1f else (prev.beatPulse * 0.78f)
                            _state.value = prev.copy(
                                beatPulse = beatSpike.coerceIn(0f, 1f),
                                bass = bass,
                                mid = mid,
                                high = high,
                                isLiveAudio = true,
                                beatIndex = if (beatSpike >= 0.99f) prev.beatIndex + 1 else prev.beatIndex,
                                sourceLabel = "LIVE FFT",
                            )
                        }
                    },
                    Visualizer.getMaxCaptureRate() / 2,
                    false,
                    true,
                )
                enabled = true
            }
            visualizer = viz
        }
    }

    fun detachAudioSession() {
        runCatching {
            visualizer?.enabled = false
            visualizer?.release()
        }
        visualizer = null
        _state.value = _state.value.copy(isLiveAudio = false, sourceLabel = "BPM CLOCK")
    }

    private fun startClockLoop() {
        clockJob?.cancel()
        clockJob = scope.launch {
            var phase = 0.0
            var lastBeat = -1
            while (isActive) {
                val now = System.currentTimeMillis()
                val liveActive = visualizer != null && (now - lastLiveSampleMs) < 400L
                if (!liveActive) {
                    if (clockEnabled) {
                        val beatsPerSec = targetBpm / 60.0
                        phase += beatsPerSec * 0.033
                        val beatNum = phase.toInt()
                        val frac = phase - beatNum
                        // Punchy exponential-style transient decay right on each beat
                        val pulse = ((1.0 - frac).let { it * it * it }).toFloat().coerceIn(0f, 1f)
                        val bass = (0.18f + pulse * 0.62f).coerceIn(0f, 1f)
                        val mid = (0.20f + abs(sin(phase * PI * 0.5)).toFloat() * 0.42f).coerceIn(0f, 1f)
                        val high = (0.12f + abs(sin(phase * PI * 2.0)).toFloat() * 0.35f).coerceIn(0f, 1f)
                        val idx = if (beatNum != lastBeat) {
                            lastBeat = beatNum
                            beatNum
                        } else {
                            _state.value.beatIndex
                        }
                        _state.value = BeatEnergyState(
                            beatPulse = pulse,
                            bass = bass,
                            mid = mid,
                            high = high,
                            bpm = targetBpm,
                            beatIndex = idx,
                            isLiveAudio = false,
                            isClockRunning = true,
                            sourceLabel = "BPM CLOCK",
                        )
                    } else {
                        _state.value = _state.value.copy(
                            beatPulse = _state.value.beatPulse * 0.85f,
                            bass = 0.08f,
                            mid = 0.08f,
                            high = 0.05f,
                            isLiveAudio = false,
                            isClockRunning = false,
                            sourceLabel = "IDLE",
                        )
                    }
                }
                delay(33L)
            }
        }
    }
}
