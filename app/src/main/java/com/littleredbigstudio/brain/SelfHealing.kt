package com.littleredbigstudio.brain

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.security.MessageDigest
import java.security.SecureRandom
import kotlin.math.min

enum class HealthStatus(val label: String) {
    HEALTHY("Healthy"),
    DEGRADED("Degraded"),
    UNAVAILABLE("Unavailable"),
    UNKNOWN("Pending"),
}

enum class CircuitState(val label: String) {
    CLOSED("Closed"),
    OPEN("Open"),
    HALF_OPEN("Half-Open"),
}

data class ComponentHealth(
    val id: String,
    val name: String,
    val status: HealthStatus = HealthStatus.UNKNOWN,
    val detail: String = "Not checked yet",
    val lastCheckedMs: Long = 0L,
    val lastLatencyMs: Long? = null,
    val circuitState: CircuitState = CircuitState.CLOSED,
    val consecutiveFailures: Int = 0,
)

data class DiagnosticEvent(
    val timestampMs: Long,
    val component: String,
    val level: String, // "INFO", "WARN", "ERROR", "HEAL"
    val message: String,
)

data class FailoverRule(
    val requested: String,
    val target: String,
    val approved: Boolean,
    val reason: String,
)

/**
 * Monitors core Studio subsystems and maintains a redacted diagnostic log.
 * Never logs secrets, raw API keys, private voice sample paths, or Red's raw source text.
 */
class SystemHealthMonitor {
    private val _components = MutableStateFlow(
        listOf(
            ComponentHealth("app_core", "App Core", HealthStatus.HEALTHY, "Native Android Compose runtime active"),
            ComponentHealth("storage", "Local Storage", HealthStatus.UNKNOWN, "Awaiting DataStore check"),
            ComponentHealth("buddy_ai", "Buddy AI (Firebase AI Logic)", HealthStatus.UNKNOWN, "Ready for first request"),
            ComponentHealth("voice_engine", "Voice Engine (TTS / Buddy)", HealthStatus.UNKNOWN, "Initializing device TTS"),
            ComponentHealth("web_research", "Web Research", HealthStatus.UNKNOWN, "Free DuckDuckGo / Wikipedia client"),
            ComponentHealth("thinking_layer", "Red's Ways Of Thinking", HealthStatus.UNKNOWN, "Integrity not yet checked"),
            ComponentHealth("network", "Network Reachability", HealthStatus.UNKNOWN, "Awaiting check"),
        ),
    )
    val components: StateFlow<List<ComponentHealth>> = _components.asStateFlow()

    private val _events = MutableStateFlow<List<DiagnosticEvent>>(emptyList())
    val events: StateFlow<List<DiagnosticEvent>> = _events.asStateFlow()

    fun report(
        id: String,
        status: HealthStatus,
        detail: String,
        latencyMs: Long? = null,
        circuitState: CircuitState? = null,
        consecutiveFailures: Int? = null,
    ) {
        val safeDetail = redactSensitive(detail)
        _components.update { list ->
            list.map { item ->
                if (item.id == id) {
                    item.copy(
                        status = status,
                        detail = safeDetail,
                        lastCheckedMs = System.currentTimeMillis(),
                        lastLatencyMs = latencyMs ?: item.lastLatencyMs,
                        circuitState = circuitState ?: item.circuitState,
                        consecutiveFailures = consecutiveFailures ?: item.consecutiveFailures,
                    )
                } else {
                    item
                }
            }
        }
    }

    fun logEvent(component: String, level: String, message: String) {
        val evt = DiagnosticEvent(
            timestampMs = System.currentTimeMillis(),
            component = component,
            level = level,
            message = redactSensitive(message),
        )
        _events.update { (listOf(evt) + it).take(60) }
    }

    fun redactSensitive(text: String): String = text
        .replace(Regex("""AIza[0-9A-Za-z\-_]{20,}"""), "[REDACTED_KEY]")
        .replace(Regex("""Bearer\s+[0-9A-Za-z\-_\.]+""", RegexOption.IGNORE_CASE), "Bearer [REDACTED]")
        .replace(Regex("""content://[^\s]+"""), "[LOCAL_URI]")
        .take(240)
}

/**
 * Permanent self-healing coordinator implementing bounded exponential backoff retries,
 * per-service circuit breakers, approved-equivalent failover validation, and unsafe-action guardrails.
 */
class SelfHealingCoordinator(
    private val healthMonitor: SystemHealthMonitor,
    private val failureThreshold: Int = 3,
    private val cooldownMs: Long = 30_000L,
) {
    private data class Breaker(
        var state: CircuitState = CircuitState.CLOSED,
        var failures: Int = 0,
        var openedAtMs: Long = 0L,
    )

    private val breakers = mutableMapOf<String, Breaker>()

    fun canAttempt(serviceId: String, nowMs: Long = System.currentTimeMillis()): Boolean {
        val b = breakers.getOrPut(serviceId) { Breaker() }
        return when (b.state) {
            CircuitState.CLOSED -> true
            CircuitState.HALF_OPEN -> true
            CircuitState.OPEN -> {
                if (nowMs - b.openedAtMs >= cooldownMs) {
                    b.state = CircuitState.HALF_OPEN
                    healthMonitor.report(
                        serviceId,
                        HealthStatus.DEGRADED,
                        "Circuit half-open — probing recovery",
                        circuitState = CircuitState.HALF_OPEN,
                        consecutiveFailures = b.failures,
                    )
                    healthMonitor.logEvent(serviceId, "HEAL", "Circuit moved to HALF_OPEN for recovery probe.")
                    true
                } else {
                    false
                }
            }
        }
    }

    fun recordSuccess(serviceId: String, detail: String, latencyMs: Long? = null) {
        val b = breakers.getOrPut(serviceId) { Breaker() }
        val wasOpen = b.state != CircuitState.CLOSED
        b.state = CircuitState.CLOSED
        b.failures = 0
        b.openedAtMs = 0L
        healthMonitor.report(
            serviceId,
            HealthStatus.HEALTHY,
            detail,
            latencyMs = latencyMs,
            circuitState = CircuitState.CLOSED,
            consecutiveFailures = 0,
        )
        if (wasOpen) {
            healthMonitor.logEvent(serviceId, "HEAL", "Service recovered; circuit CLOSED.")
        }
    }

    fun recordFailure(serviceId: String, detail: String, nowMs: Long = System.currentTimeMillis()) {
        val b = breakers.getOrPut(serviceId) { Breaker() }
        b.failures += 1
        if (b.failures >= failureThreshold) {
            b.state = CircuitState.OPEN
            b.openedAtMs = nowMs
            healthMonitor.report(
                serviceId,
                HealthStatus.UNAVAILABLE,
                "Circuit open after ${b.failures} failures: $detail",
                circuitState = CircuitState.OPEN,
                consecutiveFailures = b.failures,
            )
            healthMonitor.logEvent(serviceId, "ERROR", "Circuit OPEN after ${b.failures} failures.")
        } else {
            healthMonitor.report(
                serviceId,
                HealthStatus.DEGRADED,
                detail,
                circuitState = b.state,
                consecutiveFailures = b.failures,
            )
            healthMonitor.logEvent(serviceId, "WARN", "Failure #${b.failures}: $detail")
        }
    }

    fun resetCircuit(serviceId: String) {
        breakers[serviceId] = Breaker()
        healthMonitor.report(
            serviceId,
            HealthStatus.UNKNOWN,
            "Circuit reset by owner — ready to probe",
            circuitState = CircuitState.CLOSED,
            consecutiveFailures = 0,
        )
        healthMonitor.logEvent(serviceId, "HEAL", "Owner reset circuit breaker.")
    }

    fun circuitStateOf(serviceId: String): CircuitState = breakers[serviceId]?.state ?: CircuitState.CLOSED

    /** Runs a suspend call with bounded exponential backoff retries. */
    suspend fun <T> executeWithRetry(
        serviceId: String,
        maxAttempts: Int = 3,
        initialDelayMs: Long = 350L,
        maxDelayMs: Long = 2_400L,
        shouldRetry: (Throwable) -> Boolean = { true },
        block: suspend (attempt: Int) -> T,
    ): T {
        var lastError: Throwable? = null
        var currentDelay = initialDelayMs
        for (attempt in 1..maxAttempts) {
            try {
                val value = block(attempt)
                return value
            } catch (t: Throwable) {
                lastError = t
                if (attempt >= maxAttempts || !shouldRetry(t)) {
                    throw t
                }
                healthMonitor.logEvent(
                    serviceId,
                    "HEAL",
                    "Retrying attempt ${attempt + 1}/$maxAttempts after ${currentDelay}ms",
                )
                delay(currentDelay)
                currentDelay = min(currentDelay * 2, maxDelayMs)
            }
        }
        throw lastError ?: IllegalStateException("Retry loop ended without result")
    }

    companion object {
        val FAILOVER_POLICY: List<FailoverRule> = listOf(
            FailoverRule("gemini-4-hydrogen", "gemini-3.5-flash-lite", true, "Approved transient text/reasoning fallback"),
            FailoverRule("buddy_ai", "pollinations_openai_fast", true, "Approved free zero-key open-source fallback (Nemotron / GPT-OSS)"),
            FailoverRule("buddy_ai", "mlvoca_deepseek_r1", true, "Approved free zero-key open-source reasoning fallback (DeepSeek-R1 1.5B)"),
            FailoverRule("buddy_ai", "mlvoca_tinyllama", true, "Approved free zero-key open-source backup (TinyLlama)"),
            FailoverRule("gemini-nano-banana-2.1", "pollinations_image", true, "Approved free zero-key image fallback for covers & video plates"),
            FailoverRule("duckduckgo_research", "wikipedia_summary", true, "Approved equivalent free web summary fallback"),
            FailoverRule("web_research", "wikipedia_search", true, "Approved open web encyclopedia and knowledge search"),
            FailoverRule("web_research", "wikinews_search", true, "Approved open current events and news search"),
            FailoverRule("cloned_voice_render", "device_tts_labeled", true, "Allowed ONLY with explicit fallback label"),
            FailoverRule("singing_vocal", "spoken_tts", false, "BLOCKED: never silently swap singing to speech"),
            FailoverRule("ai_video_render", "zoom_pan_still", false, "BLOCKED: never silently swap video to a still image"),
            FailoverRule("web_search", "fabricated_answer", false, "BLOCKED: never fabricate search results"),
            FailoverRule("full_song", "short_loop", false, "BLOCKED: never silently present a loop as a full song"),
        )

        /** Rejects silent unapproved capability substitutions. */
        fun isApprovedFailover(requested: String, target: String): Boolean {
            val match = FAILOVER_POLICY.find {
                it.requested.equals(requested, ignoreCase = true) && it.target.equals(target, ignoreCase = true)
            }
            return match?.approved == true
        }

        private val UNSAFE_PATTERNS = listOf(
            Regex("""\b(disable|bypass|turn off)\s+(auth|security|pin|owner|app\s*check)\b""", RegexOption.IGNORE_CASE),
            Regex("""\b(dump|reveal|print|export)\s+(raw\s+)?(api\s*key|secret|password|private\s+voice|ways\s+of\s+thinking\s+raw)\b""", RegexOption.IGNORE_CASE),
            Regex("""\b(rm\s+-rf|drop\s+table|delete\s+all\s+projects|wipe\s+storage)\b""", RegexOption.IGNORE_CASE),
            Regex("""\b(execute|run|eval)\s+(shell|arbitrary\s+code|command)\b""", RegexOption.IGNORE_CASE),
        )

        /** Prevents ordinary prompts or uploaded files from triggering unsafe maintenance actions. */
        fun checkPromptSafety(input: String): String? {
            if (UNSAFE_PATTERNS.any { it.containsMatchIn(input) }) {
                return "Blocked by Studio safety guardrail: ordinary prompts cannot disable security, expose private files/keys, execute arbitrary code, or wipe studio data."
            }
            return null
        }
    }
}

/**
 * Local owner-mode PIN security using salted SHA-256 hashing.
 * Zero hardcoded plaintext passwords or bypass secrets.
 */
object OwnerPinSecurity {
    private val HEX = "0123456789abcdef".toCharArray()

    fun generateSalt(): String {
        val bytes = ByteArray(16)
        SecureRandom().nextBytes(bytes)
        return bytesToHex(bytes)
    }

    fun hashPin(pin: String, salt: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val input = "$salt:${pin.trim()}".toByteArray(Charsets.UTF_8)
        return bytesToHex(digest.digest(input))
    }

    fun verifyPin(pin: String, storedHash: String?, storedSalt: String?): Boolean {
        if (storedHash.isNullOrBlank() || storedSalt.isNullOrBlank()) return false
        val computed = hashPin(pin, storedSalt)
        return MessageDigest.isEqual(
            computed.toByteArray(Charsets.UTF_8),
            storedHash.toByteArray(Charsets.UTF_8),
        )
    }

    private fun bytesToHex(bytes: ByteArray): String {
        val out = CharArray(bytes.size * 2)
        bytes.forEachIndexed { idx, b ->
            val v = b.toInt() and 0xFF
            out[idx * 2] = HEX[v ushr 4]
            out[idx * 2 + 1] = HEX[v and 0x0F]
        }
        return String(out)
    }
}
