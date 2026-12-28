package com.littleredbigstudio.ui

import android.app.Application
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.littleredbigstudio.StudioApplication
import com.littleredbigstudio.audio.RvcModelInspector
import com.littleredbigstudio.audio.StudioAudioEngine
import com.littleredbigstudio.audio.StudioVideoExporter
import com.littleredbigstudio.brain.ComponentHealth
import com.littleredbigstudio.brain.DiagnosticEvent
import com.littleredbigstudio.brain.HealthStatus
import com.littleredbigstudio.brain.OwnerPinSecurity
import com.littleredbigstudio.brain.RedThinkingEngine
import com.littleredbigstudio.brain.SelfHealingCoordinator
import com.littleredbigstudio.brain.ThinkingIntegrityReport
import com.google.firebase.firestore.FirebaseFirestoreException
import com.littleredbigstudio.data.BuddyVoiceManager
import com.littleredbigstudio.data.ImageDecodeHelper
import com.littleredbigstudio.data.OperationType
import com.littleredbigstudio.data.StudioExportHelper
import com.littleredbigstudio.data.StudioRepository
import com.littleredbigstudio.data.VoicePlaybackState
import com.littleredbigstudio.data.handleFirestoreError
import com.littleredbigstudio.model.BuddyCatalog
import com.littleredbigstudio.model.BuddyMessage
import com.littleredbigstudio.model.BuddyStatus
import com.littleredbigstudio.model.BuddyTask
import com.littleredbigstudio.model.BuddyVoiceProfile
import com.littleredbigstudio.model.ChatAttachment
import com.littleredbigstudio.model.ConfigCheckpoint
import com.littleredbigstudio.model.CoverArtVersion
import com.littleredbigstudio.model.CreatorProfile
import com.littleredbigstudio.model.EntitlementState
import com.littleredbigstudio.model.MixMasteringEffects
import com.littleredbigstudio.model.MixSnapshot
import com.littleredbigstudio.model.MixTimelineClip
import com.littleredbigstudio.model.MyVoiceSongSession
import com.littleredbigstudio.model.OwnerBuddyVoiceModel
import com.littleredbigstudio.model.OwnerWorkerConfig
import com.littleredbigstudio.model.QRangeSettings
import com.littleredbigstudio.model.ResearchSource
import com.littleredbigstudio.model.RvcConversionSettings
import com.littleredbigstudio.model.RvcPreset
import com.littleredbigstudio.model.SongCreationSpec
import com.littleredbigstudio.model.StationItem
import com.littleredbigstudio.model.StemLevels
import com.littleredbigstudio.model.StoryboardScene
import com.littleredbigstudio.model.StudioArtifact
import com.littleredbigstudio.model.StudioAsyncJob
import com.littleredbigstudio.model.StudioMediaItem
import com.littleredbigstudio.model.StudioPersistedState
import com.littleredbigstudio.model.StudioProject
import com.littleredbigstudio.model.StudioTab
import com.littleredbigstudio.model.UserVoiceProfile
import com.littleredbigstudio.model.VoiceSampleKind
import com.littleredbigstudio.audio.BeatEnergyEngine
import com.littleredbigstudio.model.CollaboratorSplit
import com.littleredbigstudio.model.MindNode
import com.littleredbigstudio.model.RetentionPoint
import com.littleredbigstudio.model.VaultCertificate
import com.littleredbigstudio.model.WaveformReaction
import com.littleredbigstudio.model.YouTubePrepState
import com.littleredbigstudio.vault.VaultCryptoPdfHelper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID

private const val TAG = "StudioViewModel"

sealed interface CloudSyncState {
    data object SignedOut : CloudSyncState
    data object Syncing : CloudSyncState
    data class Synced(
        val projectCount: Int,
        val stationItemCount: Int,
        val lastMessage: String = "Synced with Firestore",
    ) : CloudSyncState
    data class Error(val message: String) : CloudSyncState
}

data class StudioUiState(
    val loaded: Boolean = false,
    val activeTab: StudioTab = StudioTab.HOME,
    val studio: StudioPersistedState = StudioPersistedState(),
    val buddyStatus: BuddyStatus = BuddyStatus.IDLE,
    val buddyMessage: String = BuddyCatalog.lineFor(BuddyStatus.IDLE),
    val chatStatus: String = "Buddy is ready (Buddy voice default).",
    val chatBusy: Boolean = false,
    val streamingReply: String = "",
    val webResearchActive: Boolean = false,
    val muted: Boolean = false,
    val pendingAttachments: List<ChatAttachment> = emptyList(),
    val createStatus: String = "Buddy will choose a compatible free route and verify the returned result.",
    val createBusy: Boolean = false,
    val storyboardBusy: Boolean = false,
    val youtubeBusy: Boolean = false,
    val videoStatus: String? = null,
    val qRangeApplied: Boolean = false,
    val authBusy: Boolean = false,
    val authFeedback: String? = null,
    val firebaseUid: String? = null,
    val firebaseEmail: String? = null,
    val firebaseDisplayName: String? = null,
    val cloudSyncState: CloudSyncState = CloudSyncState.SignedOut,
    val cloudProjectCount: Int = 0,
    val cloudStationCount: Int = 0,
    val stationError: String? = null,
    val projectFeedback: String? = null,
    val openPanelRequest: String? = null,
    val lastTranscript: String = "",
    val publicStationLoading: Boolean = false,
    val publicStationProfile: CreatorProfile? = null,
    val publicStationItems: List<StationItem> = emptyList(),
    val voiceState: VoicePlaybackState = VoicePlaybackState(),
    val healthComponents: List<ComponentHealth> = emptyList(),
    val diagnosticEvents: List<DiagnosticEvent> = emptyList(),
    val ownerUnlocked: Boolean = false,
    val ownerFeedback: String? = null,
    val ownerModelValidationNote: String? = null,
    val workerHealthBusy: Boolean = false,
    val myVoiceBusy: Boolean = false,
    val activeMixRenderBusy: Boolean = false,
    val coverArtBusy: Boolean = false,
    val coverArtError: String? = null,
    val songConceptBusy: Boolean = false,
    val recordingActive: Boolean = false,
    val micAmplitude: Float = 0f,
    val videoExportBusy: Boolean = false,
    val videoExportProgress: Float = 0f,
)

class StudioViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as StudioApplication
    private val repo = app.studioRepository
    private val firestoreRepo = app.firestoreRepository
    private val supabase = app.supabaseRepository
    private val aiRepo = app.buddyAiRepository
    private val researchRepo = app.webResearchRepository
    private val thinkingEngine = app.redThinkingEngine
    private val healthMonitor = app.healthMonitor
    private val healing = app.selfHealingCoordinator
    private val rvcWorkerClient = app.rvcWorkerClient
    private val voiceManager = BuddyVoiceManager(application, healthMonitor, rvcWorkerClient)
    private val micCaptureHandle = StudioAudioEngine.MicCaptureHandle()
    private var activeRecordingFile: File? = null

    private val pendingCameraBitmaps = mutableMapOf<String, Bitmap>()
    private var cloudJobs: List<Job> = emptyList()
    private var activeCloudUid: String? = null

    private val _uiState = MutableStateFlow(StudioUiState())
    val uiState: StateFlow<StudioUiState> = _uiState.asStateFlow()

    val isSupabaseConfigured: Boolean
        get() = supabase.isConfigured

    val isFirebaseSignedIn: Boolean
        get() = !_uiState.value.firebaseUid.isNullOrBlank()

    init {
        viewModelScope.launch {
            repo.stateFlow.collect { saved ->
                healthMonitor.report("storage", HealthStatus.HEALTHY, "${saved.projects.size} project(s) persisted locally")
                _uiState.update { current ->
                    current.copy(loaded = true, studio = saved)
                }
            }
        }
        viewModelScope.launch {
            voiceManager.state.collect { vs ->
                _uiState.update { it.copy(voiceState = vs) }
            }
        }
        viewModelScope.launch {
            healthMonitor.components.collect { list ->
                _uiState.update { it.copy(healthComponents = list) }
            }
        }
        viewModelScope.launch {
            healthMonitor.events.collect { events ->
                _uiState.update { it.copy(diagnosticEvents = events) }
            }
        }
    }

    override fun onCleared() {
        stopCloudSyncListeners()
        micCaptureHandle.stop()
        voiceManager.shutdown()
        pendingCameraBitmaps.clear()
        super.onCleared()
    }

    // ---- Firebase Auth & Cloud Firestore Sync (Auth-gated, Keyed by UID) ----
    fun stopCloudSyncListeners() {
        cloudJobs.forEach { it.cancel() }
        cloudJobs = emptyList()
        activeCloudUid = null
    }

    fun bindFirebaseUser(uid: String?, email: String?, displayName: String?) {
        val cleanUid = uid?.takeIf { it.isNotBlank() }
        if (cleanUid == null) {
            stopCloudSyncListeners()
            _uiState.update {
                it.copy(
                    firebaseUid = null,
                    firebaseEmail = null,
                    firebaseDisplayName = null,
                    cloudSyncState = CloudSyncState.SignedOut,
                    cloudProjectCount = 0,
                    cloudStationCount = 0,
                )
            }
            healthMonitor.report("cloud_sync", HealthStatus.UNAVAILABLE, "Local-only mode (sign in with Google to sync)")
            return
        }

        if (activeCloudUid == cleanUid) {
            _uiState.update {
                it.copy(firebaseEmail = email, firebaseDisplayName = displayName)
            }
            return
        }

        stopCloudSyncListeners()
        activeCloudUid = cleanUid
        _uiState.update {
            it.copy(
                firebaseUid = cleanUid,
                firebaseEmail = email,
                firebaseDisplayName = displayName,
                cloudSyncState = CloudSyncState.Syncing,
                studio = it.studio.copy(
                    userId = cleanUid,
                    entitlement = it.studio.entitlement.copy(
                        signedIn = true,
                        email = email,
                        modeLabel = "Google + Firestore",
                    ),
                ),
            )
        }
        healthMonitor.report("cloud_sync", HealthStatus.HEALTHY, "Firestore listener active for signed-in account")

        val profileJob = viewModelScope.launch {
            firestoreRepo.observeProfile(cleanUid)
                .catch { error ->
                    if (error is CancellationException) throw error
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull() ?: error
                    val msg = handleFirestoreError(fsError, OperationType.GET, "users/$cleanUid/profile/main")
                    _uiState.update { it.copy(cloudSyncState = CloudSyncState.Error(msg)) }
                }
                .collect { profileDoc ->
                    if (profileDoc != null && activeCloudUid == cleanUid) {
                        val mapped = profileDoc.toCreatorProfile()
                        updateStudioLocalOnly { it.copy(profile = mapped) }
                    }
                }
        }

        val projectsJob = viewModelScope.launch {
            firestoreRepo.observeProjects(cleanUid)
                .catch { error ->
                    if (error is CancellationException) throw error
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull() ?: error
                    val msg = handleFirestoreError(fsError, OperationType.LIST, "users/$cleanUid/projects")
                    _uiState.update { it.copy(cloudSyncState = CloudSyncState.Error(msg)) }
                    healthMonitor.report("cloud_sync", HealthStatus.DEGRADED, msg)
                }
                .collect { docs ->
                    if (activeCloudUid == cleanUid) {
                        _uiState.update { current ->
                            current.copy(
                                cloudProjectCount = docs.size,
                                cloudSyncState = CloudSyncState.Synced(
                                    projectCount = docs.size,
                                    stationItemCount = current.cloudStationCount,
                                    lastMessage = "${docs.size} project(s) synced",
                                ),
                            )
                        }
                    }
                }
        }

        val stationJob = viewModelScope.launch {
            firestoreRepo.observeStationItems(cleanUid)
                .catch { error ->
                    if (error is CancellationException) throw error
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull() ?: error
                    val msg = handleFirestoreError(fsError, OperationType.LIST, "users/$cleanUid/stationItems")
                    _uiState.update { it.copy(cloudSyncState = CloudSyncState.Error(msg)) }
                }
                .collect { docs ->
                    if (activeCloudUid == cleanUid) {
                        _uiState.update { current ->
                            current.copy(
                                cloudStationCount = docs.size,
                                cloudSyncState = CloudSyncState.Synced(
                                    projectCount = current.cloudProjectCount,
                                    stationItemCount = docs.size,
                                    lastMessage = "${current.cloudProjectCount} project(s), ${docs.size} release(s) synced",
                                ),
                            )
                        }
                    }
                }
        }

        cloudJobs = listOf(profileJob, projectsJob, stationJob)
    }

    private fun updateStudioLocalOnly(transform: (StudioPersistedState) -> StudioPersistedState) {
        val next = transform(_uiState.value.studio)
        _uiState.update { it.copy(studio = next) }
        viewModelScope.launch { repo.save(next) }
    }

    fun setAuthBusy(busy: Boolean, feedback: String? = null) {
        _uiState.update { it.copy(authBusy = busy, authFeedback = feedback ?: it.authFeedback) }
    }

    fun syncActiveProjectToCloud() {
        val uid = activeCloudUid
        if (uid.isNullOrBlank()) {
            _uiState.update { it.copy(projectFeedback = "Sign in with Google first to sync to Firestore.") }
            return
        }
        val activeProj = StudioRepository.projectFromActiveMirror(_uiState.value.studio)
        val profile = _uiState.value.studio.profile
        val items = _uiState.value.studio.stationItems
        _uiState.update { it.copy(cloudSyncState = CloudSyncState.Syncing, projectFeedback = "Syncing to Firestore…") }
        viewModelScope.launch {
            val projRes = firestoreRepo.saveProject(activeProj)
            val profRes = firestoreRepo.saveProfile(profile)
            var stationFailures = 0
            items.forEach { item ->
                if (firestoreRepo.saveStationItem(item).isFailure) stationFailures++
            }
            if (projRes.isSuccess && profRes.isSuccess && stationFailures == 0) {
                _uiState.update {
                    it.copy(
                        projectFeedback = "Synced \"${activeProj.name}\" and profile to Firestore.",
                        cloudSyncState = CloudSyncState.Synced(
                            projectCount = maxOf(it.cloudProjectCount, 1),
                            stationItemCount = maxOf(it.cloudStationCount, items.size),
                            lastMessage = "Last synced \"${activeProj.name}\"",
                        ),
                    )
                }
            } else {
                val errMsg = projRes.exceptionOrNull()?.localizedMessage
                    ?: profRes.exceptionOrNull()?.localizedMessage
                    ?: "$stationFailures station item(s) could not sync."
                _uiState.update {
                    it.copy(
                        projectFeedback = "Cloud sync issue: $errMsg",
                        cloudSyncState = CloudSyncState.Error(errMsg),
                    )
                }
            }
        }
    }

    fun syncProfileInBackground(profile: CreatorProfile) {
        if (activeCloudUid.isNullOrBlank()) return
        viewModelScope.launch {
            firestoreRepo.saveProfile(profile)
        }
    }

    fun syncProjectInBackground(project: StudioProject) {
        if (activeCloudUid.isNullOrBlank()) return
        viewModelScope.launch {
            firestoreRepo.saveProject(project)
        }
    }

    private fun updateStudio(transform: (StudioPersistedState) -> StudioPersistedState) {
        val current = _uiState.value.studio
        val mutated = transform(current)
        val activeProj = StudioRepository.projectFromActiveMirror(mutated)
        val updatedProjects = if (mutated.projects.any { it.id == activeProj.id }) {
            mutated.projects.map { if (it.id == activeProj.id) activeProj else it }
        } else {
            listOf(activeProj) + mutated.projects
        }
        val next = mutated.copy(activeProjectId = activeProj.id, projects = updatedProjects)
        _uiState.update { it.copy(studio = next) }
        viewModelScope.launch { repo.save(next) }
    }

    private fun currentProjectSummary(state: StudioPersistedState): String = buildString {
        if (state.title.isNotBlank()) append("Title: ${state.title}. ")
        if (state.brief.isNotBlank()) append("Brief: ${state.brief.take(180)}. ")
        if (state.audioName != null) append("Audio loaded: ${state.audioName}. ")
        if (state.lyrics.isNotBlank()) append("Lyrics drafted (${state.lyrics.lines().size} lines). ")
        if (state.storyboardScenes.isNotEmpty()) append("Storyboard: ${state.storyboardScenes.size} scenes (${state.aspectRatio}). ")
        append("Voice profile: ${state.voiceProfile.speakerId} (${state.voiceProfile.mood}).")
    }

    private fun activeProjectName(): String {
        val s = _uiState.value.studio
        return s.projects.find { it.id == s.activeProjectId }?.name ?: s.title.ifBlank { "My First Session" }
    }

    // ---- Navigation & UI ----
    fun selectTab(tab: StudioTab) {
        _uiState.update { it.copy(activeTab = tab) }
    }

    fun chooseBuddyTask(task: BuddyTask) {
        _uiState.update {
            it.copy(
                activeTab = task.targetTab,
                buddyStatus = BuddyStatus.THINKING,
                buddyMessage = "Opening ${task.title} — ${BuddyCatalog.lineFor(BuddyStatus.THINKING, 0)}",
            )
        }
    }

    fun jumpToPanel(panelId: String) {
        val targetTab = when (panelId) {
            "audio-voice-file-uploads", "red-qrange", "stem-studio" -> StudioTab.MIX
            "automated-storyboarding", "full-music-video", "youtube-workspace" -> StudioTab.VIDEO
            "voice-studio" -> StudioTab.HOME
            else -> StudioTab.CREATE
        }
        _uiState.update { it.copy(activeTab = targetTab, openPanelRequest = panelId) }
    }

    fun clearOpenPanelRequest() {
        _uiState.update { it.copy(openPanelRequest = null) }
    }

    // ---- Audio / Speech Controls ----
    fun toggleMute() {
        val nowMuted = !_uiState.value.muted
        if (nowMuted) voiceManager.stop()
        _uiState.update { it.copy(muted = nowMuted) }
    }

    fun stopSpeaking() {
        voiceManager.stop()
    }

    fun speakText(text: String) {
        val studio = _uiState.value.studio
        voiceManager.speakComplete(
            text = text,
            voice = studio.voiceProfile,
            ownerModel = studio.ownerBuddyModel,
            workerConfig = studio.ownerWorkerConfig,
        )
    }

    fun previewBuddyVoice() {
        val studio = _uiState.value.studio
        val ownerModel = studio.ownerBuddyModel
        val approvedModel = ownerModel?.takeIf { it.validated && it.activeDefault }
        val sample = if (approvedModel != null) {
            "Hi, I'm Buddy inside Little Red's Big Studio. Your approved ${approvedModel.displayName} model is set as my default studio voice across chat, explanations, and creative guidance."
        } else {
            "Hi, I'm Buddy inside Little Red's Big Studio. Buddy is set as your default studio voice. " +
                "This preview currently uses Android speech fallback until your trained private voice model and HTTPS worker are connected."
        }
        speakText(sample)
        _uiState.update {
            it.copy(
                chatStatus = if (approvedModel != null) {
                    "Playing Buddy default voice (${approvedModel.displayName})."
                } else {
                    "Playing complete preview (Emergency Device TTS fallback tuned for ${studio.voiceProfile.speakerId})."
                },
            )
        }
    }

    // ---- Attachments ----
    fun addAttachment(attachment: ChatAttachment, cameraBitmap: Bitmap? = null) {
        if (cameraBitmap != null) {
            pendingCameraBitmaps[attachment.id] = cameraBitmap
        }
        _uiState.update { current ->
            current.copy(
                pendingAttachments = (current.pendingAttachments + attachment).takeLast(6),
                chatStatus = "Attached ${attachment.name}. Ask Buddy about it.",
            )
        }
    }

    fun removeAttachment(id: String) {
        pendingCameraBitmaps.remove(id)
        _uiState.update { current ->
            current.copy(pendingAttachments = current.pendingAttachments.filterNot { it.id == id })
        }
    }

    fun setBuddyListening(listening: Boolean, statusMessage: String? = null) {
        _uiState.update {
            it.copy(
                buddyStatus = if (listening) BuddyStatus.LISTENING else BuddyStatus.IDLE,
                buddyMessage = statusMessage ?: BuddyCatalog.lineFor(if (listening) BuddyStatus.LISTENING else BuddyStatus.IDLE),
                chatStatus = statusMessage ?: if (listening) "Listening… speak to Buddy." else "Buddy is ready.",
            )
        }
    }

    fun setTranscript(text: String) {
        _uiState.update { it.copy(lastTranscript = text) }
    }

    fun clearChatHistory() {
        voiceManager.stop()
        updateStudio { it.copy(chatMessages = emptyList()) }
        _uiState.update { it.copy(lastTranscript = "", streamingReply = "", chatStatus = "Chat history cleared.") }
    }

    // ---- Real Buddy AI Chat + Live Web Research ----
    fun sendChatMessage(rawText: String, fromSpeech: Boolean = false, forceWebSearch: Boolean = false) {
        val clean = rawText.trim()
        if (clean.isEmpty() || _uiState.value.chatBusy) return

        // Safety guardrail blocking prompt-driven destructive/security-bypass attempts
        val safetyBlock = SelfHealingCoordinator.checkPromptSafety(clean)
        if (safetyBlock != null) {
            val blockedMsg = BuddyMessage(
                id = UUID.randomUUID().toString(),
                isUser = false,
                content = safetyBlock,
                createdAt = System.currentTimeMillis(),
                engineLabel = "Safety Guardrail",
                isError = true,
            )
            updateStudio { it.copy(chatMessages = (it.chatMessages + blockedMsg).takeLast(60)) }
            _uiState.update {
                it.copy(
                    buddyStatus = BuddyStatus.ERROR,
                    chatStatus = "Action blocked by Studio safety guardrail.",
                )
            }
            return
        }

        val attachments = _uiState.value.pendingAttachments
        val userMsg = BuddyMessage(
            id = UUID.randomUUID().toString(),
            isUser = true,
            content = clean,
            createdAt = System.currentTimeMillis(),
            attachments = attachments,
        )
        val historySnapshot = _uiState.value.studio.chatMessages

        _uiState.update {
            it.copy(
                chatBusy = true,
                streamingReply = "",
                webResearchActive = forceWebSearch,
                buddyStatus = BuddyStatus.THINKING,
                buddyMessage = BuddyCatalog.lineFor(BuddyStatus.THINKING, 0),
                chatStatus = if (forceWebSearch) "Researching live web sources…" else if (fromSpeech) "Buddy heard you — thinking…" else "Buddy is thinking…",
                pendingAttachments = emptyList(),
            )
        }
        updateStudio { it.copy(chatMessages = (it.chatMessages + userMsg).takeLast(60)) }

        viewModelScope.launch {
            try {
                // Decode up to 3 image attachments safely (<20MB)
                val bitmaps = mutableListOf<Bitmap>()
                attachments.forEach { att ->
                    val camBmp = pendingCameraBitmaps.remove(att.id)
                    if (camBmp != null) {
                        bitmaps.add(camBmp)
                    } else if (att.mimeType.startsWith("image/")) {
                        ImageDecodeHelper.loadDownsampledBitmap(app, att.uriString)?.let(bitmaps::add)
                    }
                }

                // Live web research when toggled or query clearly asks for current/web facts
                val shouldSearch = _uiState.value.studio.ownerSecurity.webResearchEnabled &&
                    (forceWebSearch || looksLikeResearchQuery(clean))
                var sources: List<ResearchSource> = emptyList()
                if (shouldSearch) {
                    val searchQuery = clean.removePrefix("/search").removePrefix("/web").removePrefix("?").trim().ifBlank { clean }
                    _uiState.update { it.copy(webResearchActive = true, chatStatus = "Searching live web for \"$searchQuery\"…") }
                    researchRepo.search(searchQuery).onSuccess { found ->
                        sources = found
                        if (found.isNotEmpty()) {
                            healthMonitor.logEvent("web_research", "INFO", "Retrieved ${found.size} live web sources for: $searchQuery")
                        }
                    }.onFailure { err ->
                        healthMonitor.logEvent("web_research", "WARN", "Search unavailable: ${err.localizedMessage}")
                    }
                    _uiState.update { it.copy(webResearchActive = false, chatStatus = "Buddy is reasoning with verified sources…") }
                }

                val sysInstruction = thinkingEngine.buildSystemInstruction(
                    userQuery = clean,
                    redThinkingEnabled = _uiState.value.studio.ownerSecurity.redThinkingEnabled,
                    projectName = activeProjectName(),
                    projectSummary = currentProjectSummary(_uiState.value.studio),
                )

                val result = aiRepo.streamChatReply(
                    systemInstruction = sysInstruction,
                    history = historySnapshot,
                    userMessage = clean,
                    researchSources = sources,
                    attachedImages = bitmaps,
                    onChunk = { partial ->
                        _uiState.update {
                            it.copy(
                                streamingReply = partial,
                                buddyStatus = BuddyStatus.WORKING,
                                chatStatus = "Buddy is responding…",
                            )
                        }
                    },
                )

                val badge = if (result.usedFallback && !result.modelUsed.contains("(")) {
                    "${result.modelUsed} (failover)"
                } else {
                    result.modelUsed
                }
                val assistantMsg = BuddyMessage(
                    id = UUID.randomUUID().toString(),
                    isUser = false,
                    content = result.text,
                    createdAt = System.currentTimeMillis(),
                    sources = sources,
                    engineLabel = badge,
                )
                updateStudio { it.copy(chatMessages = (it.chatMessages + assistantMsg).takeLast(60)) }
                _uiState.update {
                    it.copy(
                        chatBusy = false,
                        streamingReply = "",
                        webResearchActive = false,
                        buddyStatus = BuddyStatus.SUCCESS,
                        buddyMessage = BuddyCatalog.lineFor(BuddyStatus.SUCCESS, 0),
                        chatStatus = if (it.muted) "Responded via $badge." else "Speaking complete reply ($badge → Device TTS fallback).",
                    )
                }
                if (!_uiState.value.muted) {
                    speakText(result.text)
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Buddy AI chat timed out", e)
                appendBuddyError("Buddy timed out waiting for the AI model. Check your connection and try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Buddy AI chat failed", e)
                val msg = e.localizedMessage?.takeIf { it.isNotBlank() } ?: "Buddy AI request failed."
                appendBuddyError("Buddy couldn't reach Gemini or the free backup AI models right now. Check your internet connection and retry. ($msg)")
            }
        }
    }

    private fun appendBuddyError(message: String) {
        val errMsg = BuddyMessage(
            id = UUID.randomUUID().toString(),
            isUser = false,
            content = message,
            createdAt = System.currentTimeMillis(),
            engineLabel = "Error — transparent status",
            isError = true,
        )
        updateStudio { it.copy(chatMessages = (it.chatMessages + errMsg).takeLast(60)) }
        _uiState.update {
            it.copy(
                chatBusy = false,
                streamingReply = "",
                webResearchActive = false,
                buddyStatus = BuddyStatus.ERROR,
                buddyMessage = BuddyCatalog.lineFor(BuddyStatus.ERROR, 0),
                chatStatus = message,
            )
        }
    }

    private fun looksLikeResearchQuery(q: String): Boolean {
        val lower = q.lowercase().trim()
        if (lower.startsWith("/search") || lower.startsWith("/web") || lower.startsWith("?")) return true
        val triggers = listOf(
            "search", "research", "look up", "lookup", "google", "find", "browse",
            "fact check", "latest news", "recent news", "what happened", "who is", "who was",
            "what is", "what are", "where is", "when did", "when was", "tell me about",
            "history of", "release date", "grammy", "billboard", "chart", "trending",
            "youtube", "bandlab", "suno", "spotify", "chords for", "lyrics for",
            "how to master", "mixing tips", "online", "on the web", "check the web",
            "little red big smile", "boomshakalaka", "love song", "love songs",
        )
        return triggers.any { lower.contains(it) }
    }

    // ---- Voice Profile ----
    fun updateVoiceProfile(transform: (BuddyVoiceProfile) -> BuddyVoiceProfile) {
        updateStudio { it.copy(voiceProfile = transform(it.voiceProfile)) }
    }

    fun clearVoiceClone() {
        updateStudio { state ->
            state.copy(
                voiceProfile = state.voiceProfile.copy(
                    mode = "preset",
                    speakerId = "Buddy",
                    referenceName = null,
                    referenceUri = null,
                    referenceTranscript = "",
                    cloneVerified = false,
                    cloneConsentConfirmed = false,
                ),
            )
        }
    }

    // ---- Creative Fields ----
    fun updateBrief(brief: String) = updateStudio { it.copy(brief = brief) }
    fun updateLyrics(lyrics: String) = updateStudio { it.copy(lyrics = lyrics) }
    fun updateTitle(title: String) = updateStudio { state ->
        val prevTitle = state.title
        val updatedCovers = state.coverVersions.map { cv ->
            if (cv.id == state.activeCoverVersionId && (cv.titleOverlay.isBlank() || cv.titleOverlay == prevTitle)) {
                cv.copy(titleOverlay = title)
            } else {
                cv
            }
        }
        state.copy(title = title, coverVersions = updatedCovers)
    }
    fun updateDirection(direction: String) = updateStudio { it.copy(direction = direction) }
    fun updateAspectRatio(ratio: String) = updateStudio { it.copy(aspectRatio = ratio) }
    fun updateSceneCount(count: Int) = updateStudio { it.copy(sceneCount = count.coerceIn(3, 24)) }
    fun updateYouTubePrep(transform: (YouTubePrepState) -> YouTubePrepState) =
        updateStudio { it.copy(youtubePrep = transform(it.youtubePrep)) }

    fun setSourceAudio(name: String, uriString: String) {
        updateStudio { it.copy(sourceAudioName = name, sourceAudioUri = uriString) }
        _uiState.update { it.copy(createStatus = "Source audio ready: $name") }
    }

    fun setRefVoice(name: String, uriString: String) {
        updateStudio { it.copy(refVoiceName = name, refVoiceUri = uriString) }
        _uiState.update { it.copy(createStatus = "Reference voice ready: $name") }
    }

    fun generateLyricsWithBuddy() {
        if (_uiState.value.createBusy) return
        val studio = _uiState.value.studio
        val durationHint = BuddyCatalog.parseExplicitDurationSeconds(studio.brief)
        _uiState.update {
            it.copy(
                createBusy = true,
                createStatus = "Buddy is writing original lyrics via Firebase AI Logic…",
                buddyStatus = BuddyStatus.WORKING,
            )
        }
        viewModelScope.launch {
            try {
                val sysInstruction = thinkingEngine.buildSystemInstruction(
                    userQuery = "lyrics songwriting ${studio.brief}",
                    redThinkingEnabled = studio.ownerSecurity.redThinkingEnabled,
                    projectName = activeProjectName(),
                    projectSummary = currentProjectSummary(studio),
                )
                val result = aiRepo.generateLyrics(
                    systemInstruction = sysInstruction,
                    brief = studio.brief,
                    title = studio.title,
                    durationHintSeconds = durationHint,
                    onChunk = { partial ->
                        _uiState.update { s -> s.copy(studio = s.studio.copy(lyrics = partial)) }
                    },
                )
                val artifact = StudioArtifact(
                    id = UUID.randomUUID().toString(),
                    title = studio.title.ifBlank { "Buddy AI Lyrics Draft" },
                    kind = "lyrics",
                    provider = "Buddy (${result.modelUsed})",
                    contentText = result.text,
                )
                updateStudio { st ->
                    st.copy(
                        lyrics = result.text,
                        artifacts = (listOf(artifact) + st.artifacts).take(30),
                    )
                }
                _uiState.update {
                    it.copy(
                        createBusy = false,
                        createStatus = "Original lyrics written via ${result.modelUsed} and saved to project.",
                        buddyStatus = BuddyStatus.SUCCESS,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI lyrics generation failed", e)
                _uiState.update {
                    it.copy(
                        createBusy = false,
                        createStatus = "AI lyrics failed (${e.localizedMessage ?: "error"}). You can retry or use Offline Template.",
                        buddyStatus = BuddyStatus.ERROR,
                    )
                }
            }
        }
    }

    fun draftLyricsLocally() {
        val brief = _uiState.value.studio.brief
        val draft = BuddyCatalog.buildLyricsTemplate(brief)
        val artifact = StudioArtifact(
            id = UUID.randomUUID().toString(),
            title = _uiState.value.studio.title.ifBlank { "Offline Lyrics Template" },
            kind = "lyrics",
            provider = "Local Offline Template (Non-AI)",
            contentText = draft,
        )
        updateStudio { state ->
            state.copy(
                lyrics = draft,
                artifacts = (listOf(artifact) + state.artifacts).take(30),
            )
        }
        _uiState.update {
            it.copy(
                createStatus = "Offline lyrics template saved locally (clearly labeled non-AI starter).",
                buddyStatus = BuddyStatus.SUCCESS,
            )
        }
    }

    fun removeArtifact(id: String) {
        updateStudio { state -> state.copy(artifacts = state.artifacts.filterNot { it.id == id }) }
    }

    fun setCreateStatus(message: String) {
        _uiState.update { it.copy(createStatus = message) }
    }

    // ---- Audio Workshop & Non-Destructive Undo/Redo ----
    fun addUploadedFile(item: StudioMediaItem) {
        updateStudio { state ->
            val updatedFiles = (listOf(item) + state.uploadedFiles).take(24)
            when (item.kind) {
                "audio" -> state.copy(
                    uploadedFiles = updatedFiles,
                    audioName = item.name,
                    audioUri = item.uriString,
                )
                "image" -> state.copy(
                    uploadedFiles = updatedFiles,
                    referenceImageName = item.name,
                    referenceImageUri = item.uriString,
                )
                else -> state.copy(uploadedFiles = updatedFiles)
            }
        }
    }

    fun removeUploadedFile(id: String) {
        updateStudio { state -> state.copy(uploadedFiles = state.uploadedFiles.filterNot { it.id == id }) }
    }

    fun updateQRange(transform: (QRangeSettings) -> QRangeSettings) {
        updateStudio { it.copy(qRange = transform(it.qRange)) }
    }

    fun updateStemLevels(transform: (StemLevels) -> StemLevels) {
        updateStudio { it.copy(stemLevels = transform(it.stemLevels)) }
    }

    fun commitMixCheckpoint(label: String = "Mix snapshot") {
        updateStudio { state ->
            val snap = MixSnapshot(
                qRange = state.qRange,
                stemLevels = state.stemLevels,
                label = label,
            )
            state.copy(
                mixUndoStack = (state.mixUndoStack + snap).takeLast(20),
                mixRedoStack = emptyList(),
            )
        }
        _uiState.update { it.copy(qRangeApplied = true) }
        viewModelScope.launch {
            delay(1400)
            _uiState.update { it.copy(qRangeApplied = false) }
        }
    }

    fun undoMixEdit() {
        val state = _uiState.value.studio
        if (state.mixUndoStack.isEmpty()) return
        val previous = state.mixUndoStack.last()
        val currentSnap = MixSnapshot(state.qRange, state.stemLevels, "Redo point")
        updateStudio {
            it.copy(
                qRange = previous.qRange,
                stemLevels = previous.stemLevels,
                mixUndoStack = it.mixUndoStack.dropLast(1),
                mixRedoStack = (it.mixRedoStack + currentSnap).takeLast(20),
            )
        }
    }

    fun redoMixEdit() {
        val state = _uiState.value.studio
        if (state.mixRedoStack.isEmpty()) return
        val next = state.mixRedoStack.last()
        val currentSnap = MixSnapshot(state.qRange, state.stemLevels, "Undo point")
        updateStudio {
            it.copy(
                qRange = next.qRange,
                stemLevels = next.stemLevels,
                mixUndoStack = (it.mixUndoStack + currentSnap).takeLast(20),
                mixRedoStack = it.mixRedoStack.dropLast(1),
            )
        }
    }

    // ---- Storyboarding & YouTube Release Kit ----
    fun buildStoryboardWithBuddy() {
        if (_uiState.value.storyboardBusy) return
        val studio = _uiState.value.studio
        _uiState.update { it.copy(storyboardBusy = true, videoStatus = "Generating ${studio.sceneCount} scenes (${studio.aspectRatio}) via Buddy AI…") }
        viewModelScope.launch {
            try {
                val sysInstruction = thinkingEngine.buildSystemInstruction(
                    userQuery = "music video storyboard ${studio.direction}",
                    redThinkingEnabled = studio.ownerSecurity.redThinkingEnabled,
                    projectName = activeProjectName(),
                    projectSummary = currentProjectSummary(studio),
                )
                val scenes = aiRepo.generateStoryboard(
                    systemInstruction = sysInstruction,
                    trackTitle = studio.title,
                    direction = studio.direction,
                    lyrics = studio.lyrics,
                    sceneCount = studio.sceneCount,
                    aspectRatio = studio.aspectRatio,
                )
                val formatted = formatScenesText(studio.title, studio.aspectRatio, scenes)
                val artifact = StudioArtifact(
                    id = UUID.randomUUID().toString(),
                    title = "${studio.title.ifBlank { "Track" }} Storyboard (${scenes.size} scenes · ${studio.aspectRatio})",
                    kind = "storyboard",
                    provider = "Buddy (${aiRepo.probeReadinessLabel()})",
                    contentText = formatted,
                )
                updateStudio {
                    it.copy(
                        storyboard = formatted,
                        storyboardScenes = scenes,
                        artifacts = (listOf(artifact) + it.artifacts).take(30),
                    )
                }
                _uiState.update {
                    it.copy(
                        storyboardBusy = false,
                        videoStatus = "Generated ${scenes.size} structured scenes (${studio.aspectRatio}).",
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI storyboard failed", e)
                _uiState.update {
                    it.copy(
                        storyboardBusy = false,
                        videoStatus = "AI storyboard failed (${e.localizedMessage ?: "error"}). Use Offline Template if working offline.",
                    )
                }
            }
        }
    }

    fun buildStoryboardLocally() {
        val studio = _uiState.value.studio
        val baseDir = studio.direction.trim().ifBlank { "obsidian crimson performance with evolving studio light" }
        val scenes = (0 until studio.sceneCount).map { i ->
            StoryboardScene(
                number = i + 1,
                timestampLabel = "${i * 10}s-${(i + 1) * 10}s",
                shotType = if (i % 2 == 1) "moving medium shot" else "wide establishing shot",
                action = baseDir,
                lighting = "obsidian black backdrop with crimson key highlights",
                videoPrompt = "Aspect ${studio.aspectRatio}; $baseDir; coherent continuity; polished studio cinematography.",
            )
        }
        val formatted = formatScenesText(studio.title, studio.aspectRatio, scenes)
        val artifact = StudioArtifact(
            id = UUID.randomUUID().toString(),
            title = "${studio.title.ifBlank { "Untitled Track" }} Offline Storyboard (${scenes.size} scenes)",
            kind = "storyboard",
            provider = "Local Offline Template (Non-AI)",
            contentText = formatted,
        )
        updateStudio {
            it.copy(
                direction = baseDir,
                storyboard = formatted,
                storyboardScenes = scenes,
                artifacts = (listOf(artifact) + it.artifacts).take(30),
            )
        }
        _uiState.update { it.copy(videoStatus = "Saved offline storyboard template (${scenes.size} scenes · ${studio.aspectRatio}).") }
    }

    fun generateYouTubeKitWithBuddy() {
        if (_uiState.value.youtubeBusy) return
        val studio = _uiState.value.studio
        _uiState.update { it.copy(youtubeBusy = true, videoStatus = "Building YouTube release kit with Buddy AI…") }
        viewModelScope.launch {
            try {
                val sysInstruction = thinkingEngine.buildSystemInstruction(
                    userQuery = "youtube seo title description thumbnail ${studio.title} ${studio.brief}",
                    redThinkingEnabled = studio.ownerSecurity.redThinkingEnabled,
                    projectName = activeProjectName(),
                    projectSummary = currentProjectSummary(studio),
                )
                val kit = aiRepo.generateYouTubePrep(
                    systemInstruction = sysInstruction,
                    trackTitle = studio.title,
                    brief = studio.brief,
                    lyrics = studio.lyrics,
                )
                updateStudio { it.copy(youtubePrep = kit) }
                _uiState.update {
                    it.copy(
                        youtubeBusy = false,
                        videoStatus = "YouTube release kit generated and saved to project.",
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "YouTube kit generation failed", e)
                _uiState.update {
                    it.copy(
                        youtubeBusy = false,
                        videoStatus = "YouTube kit failed: ${e.localizedMessage ?: "error"}",
                    )
                }
            }
        }
    }

    private fun formatScenesText(title: String, ratio: String, scenes: List<StoryboardScene>): String {
        val header = buildString {
            if (title.isNotBlank()) append("Track: $title\n")
            append("Aspect ratio: $ratio\n\n")
        }
        return header + scenes.joinToString("\n\n") { s ->
            "### Scene ${s.number} (${s.timestampLabel})\nShot: ${s.shotType}\nAction: ${s.action}\nLighting: ${s.lighting}\nVideo prompt: ${s.videoPrompt}"
        }
    }

    // ---- Project Manager (Isolated Creative Projects + JSON Backup/Restore) ----
    fun createProject(name: String) {
        val clean = name.trim().ifBlank { "Studio Project ${_uiState.value.studio.projects.size + 1}" }
        val current = _uiState.value.studio
        val savedActive = StudioRepository.projectFromActiveMirror(current)
        val mergedList = current.projects.map { if (it.id == savedActive.id) savedActive else it }
        val newProj = StudioProject(
            id = UUID.randomUUID().toString(),
            name = clean,
            title = clean,
            updatedAt = System.currentTimeMillis(),
        )
        val next = StudioRepository.applyProjectToMirror(
            current.copy(projects = listOf(newProj) + mergedList),
            newProj,
        )
        _uiState.update { it.copy(studio = next, projectFeedback = "Created and switched to \"$clean\".") }
        viewModelScope.launch { repo.save(next) }
    }

    fun switchProject(projectId: String) {
        val current = _uiState.value.studio
        if (current.activeProjectId == projectId) return
        val target = current.projects.find { it.id == projectId } ?: return
        val savedActive = StudioRepository.projectFromActiveMirror(current)
        val mergedList = current.projects.map { if (it.id == savedActive.id) savedActive else it }
        val next = StudioRepository.applyProjectToMirror(current.copy(projects = mergedList), target)
        _uiState.update { it.copy(studio = next, projectFeedback = "Switched to \"${target.name}\".") }
        viewModelScope.launch { repo.save(next) }
    }

    fun renameActiveProject(newName: String) {
        val clean = newName.trim()
        if (clean.isEmpty()) return
        val current = _uiState.value.studio
        val updated = current.projects.map {
            if (it.id == current.activeProjectId) it.copy(name = clean, updatedAt = System.currentTimeMillis()) else it
        }
        val next = current.copy(projects = updated)
        _uiState.update { it.copy(studio = next, projectFeedback = "Renamed project to \"$clean\".") }
        viewModelScope.launch { repo.save(next) }
    }

    fun deleteProject(projectId: String) {
        val current = _uiState.value.studio
        if (current.projects.size <= 1) {
            _uiState.update { it.copy(projectFeedback = "Keep at least one active project in your Studio.") }
            return
        }
        val remaining = current.projects.filterNot { it.id == projectId }
        val nextActive = if (current.activeProjectId == projectId) remaining.first() else remaining.find { it.id == current.activeProjectId } ?: remaining.first()
        val next = StudioRepository.applyProjectToMirror(current.copy(projects = remaining), nextActive)
        _uiState.update { it.copy(studio = next, projectFeedback = "Project removed. Active: \"${nextActive.name}\".") }
        viewModelScope.launch {
            repo.save(next)
            if (!activeCloudUid.isNullOrBlank()) {
                firestoreRepo.deleteProject(projectId)
            }
        }
    }

    fun exportActiveProjectJson(): String {
        val proj = StudioRepository.projectFromActiveMirror(_uiState.value.studio)
        return repo.exportProjectBackupJson(proj)
    }

    fun importProjectBackupJson(rawJson: String) {
        repo.importProjectBackupJson(rawJson).onSuccess { imported ->
            val uniqueProj = imported.copy(
                id = UUID.randomUUID().toString(),
                updatedAt = System.currentTimeMillis(),
            )
            val current = _uiState.value.studio
            val savedActive = StudioRepository.projectFromActiveMirror(current)
            val merged = current.projects.map { if (it.id == savedActive.id) savedActive else it }
            val next = StudioRepository.applyProjectToMirror(
                current.copy(projects = listOf(uniqueProj) + merged),
                uniqueProj,
            )
            _uiState.update { it.copy(studio = next, projectFeedback = "Imported backup \"${uniqueProj.name}\" cleanly.") }
            viewModelScope.launch { repo.save(next) }
        }.onFailure { err ->
            _uiState.update { it.copy(projectFeedback = "Backup verification failed: ${err.localizedMessage}") }
        }
    }

    // ---- Owner Security, Self-Healing & Health Dashboard ----
    fun thinkingIntegrity(): ThinkingIntegrityReport = thinkingEngine.integrityReport()

    fun hasOwnerPin(): Boolean = !_uiState.value.studio.ownerSecurity.pinHash.isNullOrBlank()

    fun setupOwnerPin(pin: String) {
        val clean = pin.trim()
        if (clean.length < 4) {
            _uiState.update { it.copy(ownerFeedback = "Choose a 4+ digit Owner PIN.") }
            return
        }
        val salt = OwnerPinSecurity.generateSalt()
        val hash = OwnerPinSecurity.hashPin(clean, salt)
        updateStudio { it.copy(ownerSecurity = it.ownerSecurity.copy(pinHash = hash, pinSalt = salt)) }
        _uiState.update { it.copy(ownerUnlocked = true, ownerFeedback = "Owner PIN configured (salted SHA-256). Owner Mode unlocked.") }
    }

    fun unlockOwnerMode(pin: String) {
        val sec = _uiState.value.studio.ownerSecurity
        if (OwnerPinSecurity.verifyPin(pin, sec.pinHash, sec.pinSalt)) {
            _uiState.update { it.copy(ownerUnlocked = true, ownerFeedback = "Owner Mode unlocked.") }
        } else {
            _uiState.update { it.copy(ownerUnlocked = false, ownerFeedback = "Incorrect PIN. Owner controls remain locked.") }
        }
    }

    fun lockOwnerMode() {
        _uiState.update { it.copy(ownerUnlocked = false, ownerFeedback = "Owner Mode locked.") }
    }

    fun toggleRedThinkingLens(enabled: Boolean) {
        if (!_uiState.value.ownerUnlocked) return
        updateStudio { it.copy(ownerSecurity = it.ownerSecurity.copy(redThinkingEnabled = enabled)) }
        healthMonitor.logEvent("thinking_layer", "INFO", if (enabled) "Red's Ways Of Thinking lens enabled." else "Red's Ways Of Thinking lens paused.")
    }

    fun toggleWebResearch(enabled: Boolean) {
        if (!_uiState.value.ownerUnlocked) return
        updateStudio { it.copy(ownerSecurity = it.ownerSecurity.copy(webResearchEnabled = enabled)) }
    }

    fun runSystemHealthCheck() {
        if (!_uiState.value.ownerUnlocked) return
        val integrity = thinkingEngine.integrityReport()
        healthMonitor.report(
            "thinking_layer",
            if (integrity.verifiedIntact) HealthStatus.HEALTHY else HealthStatus.DEGRADED,
            "Verified ${integrity.loadedCount}/${integrity.expectedCount} private entries intact",
        )
        healthMonitor.report("storage", HealthStatus.HEALTHY, "${_uiState.value.studio.projects.size} isolated project(s) stored")
        healthMonitor.report(
            "voice_engine",
            if (_uiState.value.voiceState.engineReady) HealthStatus.HEALTHY else HealthStatus.UNAVAILABLE,
            _uiState.value.voiceState.statusNote,
        )
        aiRepo.probeReadinessLabel()
        viewModelScope.launch {
            researchRepo.search("Little Red Big Smile music")
        }
        healthMonitor.logEvent("app_core", "INFO", "Owner ran full system health diagnostic.")
    }

    fun resetServiceCircuit(serviceId: String) {
        if (!_uiState.value.ownerUnlocked) return
        healing.resetCircuit(serviceId)
    }

    fun createConfigCheckpoint(label: String = "Manual Checkpoint") {
        if (!_uiState.value.ownerUnlocked) return
        val s = _uiState.value.studio
        val cp = ConfigCheckpoint(
            id = UUID.randomUUID().toString(),
            label = label.trim().ifBlank { "Checkpoint" },
            voiceProfile = s.voiceProfile,
            redThinkingEnabled = s.ownerSecurity.redThinkingEnabled,
            qRange = s.qRange,
            stemLevels = s.stemLevels,
        )
        updateStudio { it.copy(checkpoints = (listOf(cp) + it.checkpoints).take(10)) }
        healthMonitor.logEvent("app_core", "HEAL", "Created rollback checkpoint: ${cp.label}")
        _uiState.update { it.copy(ownerFeedback = "Saved checkpoint \"${cp.label}\".") }
    }

    fun restoreConfigCheckpoint(id: String) {
        if (!_uiState.value.ownerUnlocked) return
        val cp = _uiState.value.studio.checkpoints.find { it.id == id } ?: return
        updateStudio {
            it.copy(
                voiceProfile = cp.voiceProfile,
                ownerSecurity = it.ownerSecurity.copy(redThinkingEnabled = cp.redThinkingEnabled),
                qRange = cp.qRange,
                stemLevels = cp.stemLevels,
            )
        }
        healthMonitor.logEvent("app_core", "HEAL", "Rolled back configuration to: ${cp.label}")
        _uiState.update { it.copy(ownerFeedback = "Restored checkpoint \"${cp.label}\".") }
    }

    // ---- Official Station & Creator Profile ----
    fun updateProfile(displayName: String, handle: String, stationName: String, bio: String, website: String) {
        val cleanHandle = handle.lowercase().replace(Regex("[^a-z0-9_-]"), "")
        val updatedProfile = _uiState.value.studio.profile.copy(
            displayName = displayName.trim().ifBlank { "Independent Creator" },
            handle = cleanHandle.ifBlank { "studio_creator" },
            stationName = stationName.trim().ifBlank { "My Official Station" },
            bio = bio.trim(),
            websiteUrl = website.trim(),
        )
        updateStudio { state ->
            state.copy(profile = updatedProfile)
        }
        syncProfileInBackground(updatedProfile)
        _uiState.update { it.copy(stationError = null) }
    }

    fun publishStationItem(kind: String, title: String, assetUrl: String, description: String) {
        val cleanTitle = title.trim()
        val cleanUrl = assetUrl.trim()
        if (cleanTitle.isEmpty()) {
            _uiState.update { it.copy(stationError = "Enter a release or project title.") }
            return
        }
        if (!cleanUrl.startsWith("https://") && !cleanUrl.startsWith("http://") && !cleanUrl.startsWith("content://")) {
            _uiState.update {
                it.copy(stationError = "Publishing requires a valid playable/viewable URL (https://, http://, or local content URI).")
            }
            return
        }
        val item = StationItem(
            id = UUID.randomUUID().toString(),
            kind = kind,
            title = cleanTitle,
            description = description.trim(),
            assetUrl = cleanUrl,
            visibility = "public",
        )
        updateStudio { it.copy(stationItems = listOf(item) + it.stationItems) }
        if (!activeCloudUid.isNullOrBlank()) {
            viewModelScope.launch { firestoreRepo.saveStationItem(item) }
        }
        _uiState.update { it.copy(stationError = null) }
    }

    fun deleteStationItem(id: String) {
        updateStudio { state -> state.copy(stationItems = state.stationItems.filterNot { it.id == id }) }
        if (!activeCloudUid.isNullOrBlank()) {
            viewModelScope.launch { firestoreRepo.deleteStationItem(id) }
        }
    }

    fun loadPublicStation(handle: String) {
        val clean = handle.trim().lowercase()
        val local = _uiState.value.studio
        if (clean == local.profile.handle.lowercase()) {
            _uiState.update {
                it.copy(
                    publicStationLoading = false,
                    publicStationProfile = local.profile,
                    publicStationItems = local.stationItems,
                )
            }
            return
        }
        _uiState.update { it.copy(publicStationLoading = true) }
        viewModelScope.launch {
            val result = supabase.fetchPublicStation(clean)
            result.onSuccess { data ->
                _uiState.update {
                    it.copy(
                        publicStationLoading = false,
                        publicStationProfile = data?.profile,
                        publicStationItems = data?.items.orEmpty(),
                    )
                }
            }.onFailure {
                _uiState.update {
                    it.copy(
                        publicStationLoading = false,
                        publicStationProfile = null,
                        publicStationItems = emptyList(),
                    )
                }
            }
        }
    }

    // ---- Optional Cloud Auth (Supabase) ----
    fun signIn(email: String, password: String, onSuccess: () -> Unit) {
        if (email.isBlank() || password.length < 8) {
            _uiState.update { it.copy(authFeedback = "Enter a valid email and an 8+ character password.") }
            return
        }
        _uiState.update { it.copy(authBusy = true, authFeedback = null) }
        viewModelScope.launch {
            val res = supabase.signIn(email.trim(), password)
            res.onSuccess { auth ->
                updateStudio { state ->
                    state.copy(
                        accessToken = auth.accessToken,
                        refreshToken = auth.refreshToken,
                        userId = auth.userId,
                        profile = state.profile.copy(displayName = auth.displayName),
                        entitlement = EntitlementState(
                            signedIn = true,
                            email = auth.email,
                            trialActive = true,
                            modeLabel = "Cloud account",
                        ),
                    )
                }
                _uiState.update { it.copy(authBusy = false, authFeedback = "Signed in as ${auth.email}.") }
                onSuccess()
            }.onFailure { err ->
                _uiState.update { it.copy(authBusy = false, authFeedback = err.message ?: "Sign in failed.") }
            }
        }
    }

    fun signUp(email: String, password: String, displayName: String, onSuccess: () -> Unit) {
        if (email.isBlank() || password.length < 8) {
            _uiState.update { it.copy(authFeedback = "Enter a valid email and an 8+ character password.") }
            return
        }
        _uiState.update { it.copy(authBusy = true, authFeedback = null) }
        viewModelScope.launch {
            val res = supabase.signUp(email.trim(), password, displayName.ifBlank { "Creator" })
            res.onSuccess { auth ->
                updateStudio { state ->
                    state.copy(
                        accessToken = auth.accessToken,
                        refreshToken = auth.refreshToken,
                        userId = auth.userId,
                        profile = state.profile.copy(displayName = auth.displayName),
                        entitlement = EntitlementState(
                            signedIn = true,
                            email = auth.email,
                            trialActive = true,
                            modeLabel = "Cloud account",
                        ),
                    )
                }
                _uiState.update { it.copy(authBusy = false, authFeedback = "Welcome to the Studio, ${auth.displayName}!") }
                onSuccess()
            }.onFailure { err ->
                _uiState.update { it.copy(authBusy = false, authFeedback = err.message ?: "Could not create account.") }
            }
        }
    }

    fun sendPasswordReset(email: String) {
        if (email.isBlank()) {
            _uiState.update { it.copy(authFeedback = "Enter your account email first.") }
            return
        }
        _uiState.update { it.copy(authBusy = true, authFeedback = null) }
        viewModelScope.launch {
            val res = supabase.sendPasswordReset(email.trim())
            res.onSuccess {
                _uiState.update { it.copy(authBusy = false, authFeedback = "Password reset email sent.") }
            }.onFailure { err ->
                _uiState.update { it.copy(authBusy = false, authFeedback = err.message ?: "Reset request failed.") }
            }
        }
    }

    fun signOut() {
        stopCloudSyncListeners()
        updateStudio { state ->
            state.copy(
                accessToken = null,
                refreshToken = null,
                userId = null,
                entitlement = EntitlementState(),
            )
        }
        _uiState.update {
            it.copy(
                firebaseUid = null,
                firebaseEmail = null,
                firebaseDisplayName = null,
                cloudSyncState = CloudSyncState.SignedOut,
                cloudProjectCount = 0,
                cloudStationCount = 0,
                authFeedback = "Signed out. Local studio projects remain safely on this device.",
            )
        }
    }

    fun clearAuthFeedback() {
        _uiState.update { it.copy(authFeedback = null) }
    }

    fun openExternalUrl(url: String) {
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            app.startActivity(intent)
        }
    }

    fun openRedYouTubeChannel() = openExternalUrl(RedThinkingEngine.RED_YOUTUBE_URL)

    fun shareText(title: String, text: String) {
        runCatching {
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, title)
                putExtra(Intent.EXTRA_TEXT, text)
            }
            val chooser = Intent.createChooser(intent, "Share from Little Red's Big Studio").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            app.startActivity(chooser)
        }
    }

    // ---- Award-Winning Studio Enhancements ----
    fun setRoomPalette(paletteId: String) {
        updateStudioLocalOnly { it.copy(roomPaletteId = paletteId) }
    }

    fun setOledTrueBlack(enabled: Boolean) {
        updateStudioLocalOnly { it.copy(oledTrueBlack = enabled) }
    }

    fun selectCoverStyle(styleId: String) {
        updateStudio { it.copy(selectedCoverStyleId = styleId) }
    }

    fun updateBpm(bpm: Int) {
        val clamped = bpm.coerceIn(55, 200)
        BeatEnergyEngine.setBpm(clamped)
        updateStudio { it.copy(bpm = clamped) }
    }

    fun addMindNode(
        title: String,
        body: String,
        category: String,
        connectToId: String? = null,
    ) {
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty()) return
        val existing = _uiState.value.studio.mindNodes.ifEmpty {
            listOf(
                MindNode("core_red", "Big Smile Culture", "Be kind, stay creative, protect your voice and peace while building lasting art.", "thinking", 0.50f, 0.48f, listOf("core_masters", "core_hook", "core_garden")),
                MindNode("core_masters", "You Own Your Masters", "Every vocal, stem, lyric, and story belongs 100% to you with full creative authorship.", "thinking", 0.22f, 0.26f, listOf("core_red", "core_cinema")),
                MindNode("core_hook", "First 8-Second Hook", "Catch listeners before the scroll with an undeniable vocal line or crimson visual contrast.", "hook", 0.78f, 0.28f, listOf("core_red", "core_chorus")),
                MindNode("core_garden", "Midnight Voice Seeds", "Raw 2 AM hummed melodies often carry more soul than polished studio starts.", "voice", 0.25f, 0.72f, listOf("core_red", "core_chorus")),
                MindNode("core_cinema", "Obsidian + Crimson Light", "Visual worlds steeped in velvet black, glossy ruby highlights, and warm candle gold.", "project", 0.76f, 0.74f, listOf("core_masters", "core_chorus")),
                MindNode("core_chorus", "Chorus Lift", "Strip drums one bar before the final chorus so the return hits with maximum heart.", "lyric", 0.52f, 0.82f, listOf("core_hook", "core_garden")),
            )
        }
        val idx = existing.size
        val angle = (idx * 2.39996) // golden-angle spread so stars never pile up
        val radius = 0.24f + ((idx % 4) * 0.06f)
        val nx = (0.5f + kotlin.math.cos(angle).toFloat() * radius).coerceIn(0.14f, 0.86f)
        val ny = (0.5f + kotlin.math.sin(angle).toFloat() * radius).coerceIn(0.16f, 0.84f)
        val node = MindNode(
            id = "star_${UUID.randomUUID().toString().take(8)}",
            title = cleanTitle,
            body = body.trim().ifBlank { "Fresh creative seed." },
            category = category,
            x = nx,
            y = ny,
            connectedIds = if (connectToId != null) listOf(connectToId) else emptyList(),
        )
        val linked = existing.map { existingNode ->
            if (existingNode.id == connectToId && node.id !in existingNode.connectedIds) {
                existingNode.copy(connectedIds = existingNode.connectedIds + node.id)
            } else {
                existingNode
            }
        } + node
        updateStudioLocalOnly { it.copy(mindNodes = linked) }
    }

    fun removeMindNode(id: String) {
        if (id.startsWith("core_")) return
        updateStudioLocalOnly { state ->
            val filtered = state.mindNodes
                .filterNot { it.id == id }
                .map { it.copy(connectedIds = it.connectedIds.filterNot { cid -> cid == id }) }
            state.copy(mindNodes = filtered)
        }
    }

    fun sealVaultCertificate(isrcCode: String, splits: List<CollaboratorSplit>) {
        val current = _uiState.value.studio
        val activeProj = StudioRepository.projectFromActiveMirror(current)
        val creator = current.profile.displayName.ifBlank { "Independent Creator" }
        val now = System.currentTimeMillis()
        val hash = VaultCryptoPdfHelper.computeMasterSha256(
            creatorName = creator,
            project = activeProj,
            timestampMs = now,
            splits = splits,
        )
        val cert = VaultCertificate(
            id = UUID.randomUUID().toString(),
            sha256Hash = hash,
            createdAt = now,
            isrcCode = isrcCode.trim(),
            ownerName = creator,
            splits = splits,
        )
        updateStudio { it.copy(vaultCertificate = cert) }
        _uiState.update { it.copy(projectFeedback = "Release Vault sealed with SHA-256 fingerprint.") }
    }

    fun addWaveformReaction(secondMark: Int, emoji: String, note: String) {
        val author = _uiState.value.studio.profile.displayName.ifBlank { "Creator" }
        val reaction = WaveformReaction(
            id = UUID.randomUUID().toString(),
            secondMark = secondMark.coerceAtLeast(0),
            emoji = emoji,
            author = author,
            note = note.trim(),
        )
        updateStudio { it.copy(waveformReactions = (it.waveformReactions + reaction).takeLast(40)) }
    }

    fun removeWaveformReaction(id: String) {
        updateStudio { it.copy(waveformReactions = it.waveformReactions.filterNot { r -> r.id == id }) }
    }

    fun saveRetentionPoints(points: List<RetentionPoint>) {
        updateStudio { it.copy(retentionPoints = points) }
        _uiState.update { it.copy(videoStatus = "Imported ${points.size} YouTube retention points.") }
    }

    fun createQuickCaptureProject(spokenText: String, bpm: Int) {
        val clean = spokenText.trim()
        if (clean.isEmpty()) return
        val projTitle = clean.split(Regex("\\s+")).take(4).joinToString(" ").replaceFirstChar { it.uppercase() }
        val current = _uiState.value.studio
        val savedActive = StudioRepository.projectFromActiveMirror(current)
        val mergedList = current.projects.map { if (it.id == savedActive.id) savedActive else it }
        val newProj = StudioProject(
            id = UUID.randomUUID().toString(),
            name = projTitle,
            title = projTitle,
            brief = clean,
            bpm = bpm.coerceIn(55, 200),
            updatedAt = System.currentTimeMillis(),
        )
        val next = StudioRepository.applyProjectToMirror(
            current.copy(projects = listOf(newProj) + mergedList),
            newProj,
        )
        BeatEnergyEngine.setBpm(newProj.bpm)
        _uiState.update {
            it.copy(
                studio = next,
                activeTab = StudioTab.CREATE,
                createStatus = "Voice spark saved as \"$projTitle\" (${newProj.bpm} BPM).",
                projectFeedback = "Quick-captured \"$projTitle\".",
            )
        }
        viewModelScope.launch { repo.save(next) }
    }

    fun runDeepProducerCritique() {
        val studio = _uiState.value.studio
        val prompt = buildString {
            append("Act as an incisive, honest A&R producer for an independent creator. ")
            append("Give 3 ranked timestamped fixes + 1 big win for this track:\n")
            append("Title: ${studio.title.ifBlank { "Untitled" }}\n")
            append("BPM: ${studio.bpm} | Ceiling: ${"%.1f".format(studio.qRange.ceilingDb)} dB\n")
            if (studio.brief.isNotBlank()) append("Brief: ${studio.brief.take(300)}\n")
            if (studio.lyrics.isNotBlank()) append("Lyrics:\n${studio.lyrics.take(500)}")
        }
        selectTab(StudioTab.HOME)
        sendChatMessage(prompt)
    }

    fun applyMixPreset(presetId: String) {
        commitMixCheckpoint("Before $presetId")
        val preset = when (presetId) {
            "universal_lufs" -> QRangeSettings(range = 76f, warmth = 68f, glue = 78f, ceilingDb = -1.0f, pan = 0f, eqLow = 1.5f, eqMid = 1.5f, eqHigh = 2.0f)
            "fire_punch", "radio_punch" -> QRangeSettings(range = 84f, warmth = 62f, glue = 86f, ceilingDb = -0.2f, pan = 0f, eqLow = 3.2f, eqMid = 1.8f, eqHigh = 3.5f)
            "tape_clarity", "vocal_forward" -> QRangeSettings(range = 72f, warmth = 74f, glue = 72f, ceilingDb = -0.4f, pan = 0f, eqLow = -1.0f, eqMid = 4.0f, eqHigh = 2.8f)
            "spatial_warmth", "velvet_warmth" -> QRangeSettings(range = 68f, warmth = 82f, glue = 74f, ceilingDb = -0.4f, pan = 0f, eqLow = 2.5f, eqMid = 0.8f, eqHigh = 0.4f)
            "sub_club", "late_night" -> QRangeSettings(range = 78f, warmth = 76f, glue = 82f, ceilingDb = -0.3f, pan = 0f, eqLow = 5.0f, eqMid = -0.5f, eqHigh = 1.5f)
            else -> QRangeSettings()
        }
        updateStudio { cur ->
            val updatedEffects = when (presetId) {
                "universal_lufs" -> cur.mixEffects.copy(targetLufs = -14.0f, compressorRatio = 3.2f, vocalPresenceDb = 1.8f, reverbMix = 0.12f)
                "fire_punch", "radio_punch" -> cur.mixEffects.copy(targetLufs = -11.5f, compressorRatio = 4.4f, vocalPresenceDb = 2.5f, reverbMix = 0.10f)
                "tape_clarity", "vocal_forward" -> cur.mixEffects.copy(targetLufs = -13.5f, compressorRatio = 3.0f, vocalPresenceDb = 4.2f, reverbMix = 0.14f)
                "spatial_warmth", "velvet_warmth" -> cur.mixEffects.copy(targetLufs = -14.0f, compressorRatio = 2.4f, vocalPresenceDb = 1.5f, reverbMix = 0.26f)
                "sub_club", "late_night" -> cur.mixEffects.copy(targetLufs = -12.0f, compressorRatio = 4.0f, vocalPresenceDb = 1.2f, reverbMix = 0.16f)
                else -> MixMasteringEffects()
            }
            cur.copy(qRange = preset, mixEffects = updatedEffects)
        }
        _uiState.update { it.copy(qRangeApplied = true) }
        viewModelScope.launch {
            delay(1400)
            _uiState.update { it.copy(qRangeApplied = false) }
        }
    }

    fun cycleDailyRedism(totalQuotes: Int) {
        val safeTotal = totalQuotes.coerceAtLeast(1)
        updateStudioLocalOnly { it.copy(dailyRedismIndex = (it.dailyRedismIndex + 1) % safeTotal) }
    }

    fun toggleChallengeCompleted(challengeId: String) {
        updateStudioLocalOnly { state ->
            val current = state.completedChallenges.toSet()
            val updated = if (challengeId in current) current - challengeId else current + challengeId
            state.copy(completedChallenges = updated.toList())
        }
    }

    fun handleVoiceCommand(
        spokenText: String,
        onOpenMindOfRed: () -> Unit,
        onOpenVault: () -> Unit,
        onOpenLegends: () -> Unit = {},
        onOpenMyVoiceSong: () -> Unit = {},
        onOpenVoiceLibrary: () -> Unit = {},
    ): String {
        val lower = spokenText.lowercase().trim()
        return when {
            "my voice" in lower || "put my voice" in lower -> {
                onOpenMyVoiceSong()
                "Opening My Voice In This Song."
            }
            "voice library" in lower || "voice profile" in lower -> {
                onOpenVoiceLibrary()
                "Opening Voice-Model Library."
            }
            "legend" in lower || "honor" in lower || "redism" in lower || "challenge" in lower -> {
                onOpenLegends()
                "Opening the Hall of Legends."
            }
            "mind" in lower || "constellation" in lower -> {
                onOpenMindOfRed()
                "Opening Creative Constellation."
            }
            "vault" in lower || "certificate" in lower || "split" in lower -> {
                onOpenVault()
                "Opening the Release Vault."
            }
            "voice studio" in lower || "voice lab" in lower -> {
                jumpToPanel("voice-studio")
                "Opened Voice Studio."
            }
            "mix" in lower || "q-range" in lower || "qrange" in lower || "master" in lower -> {
                selectTab(StudioTab.MIX)
                "Switched to Main Studio (Mix)."
            }
            "cinema" in lower || "video" in lower || "storyboard" in lower -> {
                selectTab(StudioTab.VIDEO)
                "Switched to Cinema Room (Video)."
            }
            "create" in lower || "lyric" in lower || "song" in lower || "forge" in lower -> {
                selectTab(StudioTab.CREATE)
                "Switched to Creative Forge."
            }
            "artist" in lower || "loft" in lower || "station" in lower || "hearth" in lower -> {
                selectTab(StudioTab.ARTISTS)
                "Switched to The Hearth & Listening Loft."
            }
            "home" in lower || "buddy" in lower -> {
                selectTab(StudioTab.HOME)
                "Returned Home to Buddy."
            }
            "checkpoint" in lower || "save mix" in lower -> {
                commitMixCheckpoint("Voice checkpoint")
                "Mix checkpoint saved."
            }
            "oled on" in lower || "true black" in lower -> {
                setOledTrueBlack(true)
                "OLED True-Black Mode enabled."
            }
            "oled off" in lower -> {
                setOledTrueBlack(false)
                "OLED True-Black Mode disabled."
            }
            "critique" in lower || "review" in lower -> {
                runDeepProducerCritique()
                "Sent your track to Buddy for deep A&R critique."
            }
            else -> {
                selectTab(StudioTab.HOME)
                sendChatMessage(spokenText, fromSpeech = true)
                "Sent to Buddy: \"$spokenText\""
            }
        }
    }

    // ---- 1. Owner-Only Private Trained Buddy Voice Model & Worker ----
    fun importAndValidateOwnerBuddyModel(
        primaryUri: Uri,
        primaryName: String,
        indexUri: Uri? = null,
        indexName: String? = null,
        configUri: Uri? = null,
    ) {
        if (!_uiState.value.ownerUnlocked) return
        _uiState.update { it.copy(ownerModelValidationNote = "Inspecting voice model binary headers & compatibility…") }
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                val privDir = StudioExportHelper.privateBuddyVoiceDir(app)
                val safeName = primaryName.replace(Regex("[^A-Za-z0-9._-]"), "_")
                val primaryDest = File(privDir, "buddy_model_$safeName")
                if (!StudioExportHelper.copyUriToPrivateFile(app, primaryUri, primaryDest)) {
                    return@withContext null to "Could not read selected model file into private storage."
                }
                val indexDest = if (indexUri != null) {
                    val safeIdx = (indexName ?: "model.index").replace(Regex("[^A-Za-z0-9._-]"), "_")
                    File(privDir, "buddy_index_$safeIdx").takeIf {
                        StudioExportHelper.copyUriToPrivateFile(app, indexUri, it)
                    }
                } else {
                    null
                }
                val configDest = if (configUri != null) {
                    File(privDir, "buddy_config.json").takeIf {
                        StudioExportHelper.copyUriToPrivateFile(app, configUri, it)
                    }
                } else {
                    null
                }
                val inspection = RvcModelInspector.inspectModelBundle(
                    primaryFile = primaryDest,
                    primaryName = primaryName,
                    indexFile = indexDest,
                    indexName = indexName,
                    configFile = configDest,
                )
                if (!inspection.valid) {
                    runCatching { primaryDest.delete() }
                    runCatching { indexDest?.delete() }
                    runCatching { configDest?.delete() }
                }
                val candidate = if (inspection.valid) {
                    OwnerBuddyVoiceModel(
                        id = UUID.randomUUID().toString(),
                        displayName = primaryName.substringBeforeLast('.').ifBlank { "Buddy Trained Voice" },
                        format = inspection.extension,
                        architecture = inspection.architecture.label,
                        sampleRateHz = inspection.sampleRateHz.takeIf { it > 0 } ?: 40000,
                        f0PitchGuided = inspection.f0PitchGuided ?: true,
                        embedderHint = inspection.embedderHint,
                        primaryPath = primaryDest.absolutePath,
                        indexPath = indexDest?.absolutePath,
                        configPath = configDest?.absolutePath,
                        fileSizeBytes = inspection.fileSizeBytes,
                        sha256 = inspection.sha256,
                        validated = true,
                        validationSummary = inspection.summary,
                        testApproved = false,
                        activeDefault = false,
                    )
                } else {
                    null
                }
                val reportMsg = if (inspection.valid) {
                    "Verified ${inspection.summary} (${inspection.detectedKeyCount} entries, SHA ${inspection.sha256.take(10)}…). Run approval test speech before activating."
                } else {
                    "Rejected: ${inspection.issues.joinToString(" ")}"
                }
                candidate to reportMsg
            }

            val (model, note) = result
            if (model != null) {
                updateStudioLocalOnly { it.copy(ownerBuddyModel = model) }
                healthMonitor.logEvent("voice_engine", "INFO", "Owner validated candidate voice model: ${model.architecture}")
            } else {
                healthMonitor.logEvent("voice_engine", "WARN", note)
            }
            _uiState.update { it.copy(ownerModelValidationNote = note, ownerFeedback = note) }
        }
    }

    fun runOwnerModelTestSpeech() {
        if (!_uiState.value.ownerUnlocked) return
        val candidate = _uiState.value.studio.ownerBuddyModel ?: run {
            _uiState.update { it.copy(ownerFeedback = "Import and validate a voice model first.") }
            return
        }
        val testCandidate = candidate.copy(activeDefault = true)
        val worker = _uiState.value.studio.ownerWorkerConfig
        val testPhrase = "Approval test for Little Red's Big Studio. Checking pronunciation of RVC, LUFS, and BPM alongside natural pacing so Buddy speaks every response completely without cutting off."
        voiceManager.speakComplete(
            text = testPhrase,
            voice = _uiState.value.studio.voiceProfile.copy(speakerId = "Buddy"),
            ownerModel = testCandidate,
            workerConfig = worker,
        )
        _uiState.update {
            it.copy(
                ownerFeedback = if (rvcWorkerClient.isValidWorkerUrl(worker.workerUrl)) {
                    "Streaming approval test through private HTTPS worker using ${candidate.displayName}…"
                } else {
                    "Candidate model verified locally; HTTPS RVC worker offline so Emergency Device TTS preview is playing. Connect your free Colab/Applio worker for neural synthesis."
                },
            )
        }
    }

    fun approveAndActivateOwnerBuddyModel() {
        if (!_uiState.value.ownerUnlocked) return
        val current = _uiState.value.studio.ownerBuddyModel ?: return
        if (!current.validated) {
            _uiState.update { it.copy(ownerFeedback = "Model did not pass binary validation.") }
            return
        }
        val approved = current.copy(testApproved = true, activeDefault = true)
        updateStudio {
            it.copy(
                ownerBuddyModel = approved,
                voiceProfile = it.voiceProfile.copy(
                    mode = "rvc_owner_default",
                    speakerId = "Buddy",
                    cloneVerified = true,
                    cloneConsentConfirmed = true,
                ),
            )
        }
        createConfigCheckpoint("Approved ${approved.displayName}")
        healthMonitor.report("voice_engine", HealthStatus.HEALTHY, "Default Buddy voice: ${approved.displayName} (${approved.architecture})")
        _uiState.update {
            it.copy(ownerFeedback = "Approved! \"${approved.displayName}\" is now Buddy's app-wide default voice.")
        }
    }

    fun clearOwnerBuddyModel() {
        if (!_uiState.value.ownerUnlocked) return
        viewModelScope.launch(Dispatchers.IO) {
            StudioExportHelper.privateBuddyVoiceDir(app).listFiles()?.forEach { runCatching { it.delete() } }
        }
        updateStudioLocalOnly {
            it.copy(
                ownerBuddyModel = null,
                voiceProfile = it.voiceProfile.copy(mode = "preset", speakerId = "Buddy", cloneVerified = false),
            )
        }
        _uiState.update { it.copy(ownerModelValidationNote = null, ownerFeedback = "Cleared private owner voice model.") }
    }

    fun updateOwnerWorkerConfig(url: String, sharedToken: String) {
        if (!_uiState.value.ownerUnlocked) return
        updateStudioLocalOnly {
            it.copy(
                ownerWorkerConfig = it.ownerWorkerConfig.copy(
                    workerUrl = url.trim(),
                    sharedToken = sharedToken.trim(),
                ),
            )
        }
    }

    fun testOwnerWorkerConnection() {
        if (!_uiState.value.ownerUnlocked) return
        val cfg = _uiState.value.studio.ownerWorkerConfig
        _uiState.update { it.copy(workerHealthBusy = true) }
        viewModelScope.launch {
            val res = rvcWorkerClient.checkHealth(cfg)
            updateStudioLocalOnly {
                it.copy(
                    ownerWorkerConfig = it.ownerWorkerConfig.copy(
                        connected = res.reachable,
                        lastHealthStatus = res.statusLabel,
                        lastCheckedAt = System.currentTimeMillis(),
                    ),
                )
            }
            _uiState.update { it.copy(workerHealthBusy = false, ownerFeedback = res.statusLabel) }
        }
    }

    // ---- 2. Full Private Voice-Model Library & Microphone Diagnostics ----
    private fun activeOwnerScopeId(): String = activeCloudUid ?: "local-device"

    fun createVoiceProfile(
        name: String,
        sampleKind: VoiceSampleKind,
        pitchMethod: String = "RMVPE",
        embedder: String = "ContentVec",
        sampleRateHz: Int = 40000,
    ) {
        val clean = name.trim().ifBlank { "My Voice ${_uiState.value.studio.userVoiceProfiles.size + 1}" }
        val profile = UserVoiceProfile(
            id = UUID.randomUUID().toString(),
            ownerUid = activeOwnerScopeId(),
            name = clean,
            sampleKind = sampleKind,
            pitchMethod = pitchMethod,
            embedder = embedder,
            sampleRateHz = sampleRateHz,
        )
        updateStudioLocalOnly { st ->
            st.copy(
                userVoiceProfiles = listOf(profile) + st.userVoiceProfiles,
                activeVoiceProfileId = profile.id,
            )
        }
        selectActiveVoiceProfile(profile.id)
    }

    fun renameVoiceProfile(id: String, newName: String) {
        val clean = newName.trim()
        if (clean.isEmpty()) return
        val scopeId = activeOwnerScopeId()
        updateStudioLocalOnly { st ->
            st.copy(
                userVoiceProfiles = st.userVoiceProfiles.map {
                    if (it.id == id && it.ownerUid == scopeId) it.copy(name = clean, updatedAt = System.currentTimeMillis()) else it
                },
            )
        }
    }

    fun selectActiveVoiceProfile(id: String) {
        updateStudio { st ->
            st.copy(
                activeVoiceProfileId = id,
                myVoiceSession = st.myVoiceSession.copy(activeVoiceProfileId = id),
            )
        }
    }

    fun deleteVoiceProfile(id: String) {
        val scopeId = activeOwnerScopeId()
        val target = _uiState.value.studio.userVoiceProfiles.find { it.id == id && it.ownerUid == scopeId } ?: return
        viewModelScope.launch(Dispatchers.IO) {
            target.recordingPaths.forEach { runCatching { File(it).delete() } }
            target.modelPath?.let { runCatching { File(it).delete() } }
            target.indexPath?.let { runCatching { File(it).delete() } }
        }
        updateStudio { st ->
            val rem = st.userVoiceProfiles.filterNot { it.id == id && it.ownerUid == scopeId }
            val nextId = if (st.activeVoiceProfileId == id) rem.firstOrNull { it.ownerUid == scopeId }?.id else st.activeVoiceProfileId
            st.copy(
                userVoiceProfiles = rem,
                activeVoiceProfileId = nextId,
                myVoiceSession = if (st.myVoiceSession.activeVoiceProfileId == id) {
                    st.myVoiceSession.copy(activeVoiceProfileId = nextId)
                } else {
                    st.myVoiceSession
                },
            )
        }
    }

    fun addVoiceSampleToProfile(
        profileId: String?,
        uri: Uri,
        declaredKind: VoiceSampleKind,
    ) {
        val scopeId = activeOwnerScopeId()
        val targetProfile = _uiState.value.studio.userVoiceProfiles
            .firstOrNull { (profileId == null || it.id == profileId) && it.ownerUid == scopeId }
            ?: run {
                val created = UserVoiceProfile(
                    id = UUID.randomUUID().toString(),
                    ownerUid = scopeId,
                    name = "My ${declaredKind.label} Voice",
                    sampleKind = declaredKind,
                )
                updateStudioLocalOnly { st ->
                    st.copy(
                        userVoiceProfiles = listOf(created) + st.userVoiceProfiles,
                        activeVoiceProfileId = created.id,
                    )
                }
                created
            }

        _uiState.update { it.copy(myVoiceBusy = true) }
        viewModelScope.launch {
            val outcome = withContext(Dispatchers.IO) {
                val dir = File(StudioExportHelper.privateUserVoicesDir(app, scopeId), targetProfile.id).apply { mkdirs() }
                val dest = File(dir, "sample_${System.currentTimeMillis()}.wav")
                // Try direct copy and PCM decode -> write clean normalized WAV for analysis
                val tmp = File(dir, "raw_${System.currentTimeMillis()}.bin")
                if (!StudioExportHelper.copyUriToPrivateFile(app, uri, tmp)) {
                    return@withContext null to "Could not read selected voice sample."
                }
                val decoded = runCatching {
                    StudioAudioEngine.decodeAudioToPcm(app, Uri.fromFile(tmp).toString(), maxSeconds = 240)
                }.getOrNull()
                runCatching { tmp.delete() }
                if (decoded == null || decoded.samples.isEmpty()) {
                    return@withContext null to "Unsupported or empty audio sample."
                }
                val mono = StudioAudioEngine.toMono(decoded.samples, decoded.channels)
                StudioAudioEngine.writeMonoWav(mono, decoded.sampleRateHz, dest)
                val diag = StudioAudioEngine.analyzeVoiceSample(mono, decoded.sampleRateHz, declaredKind)
                (dest.absolutePath to diag) to null
            }

            val pair = outcome.first
            val err = outcome.second
            if (pair == null) {
                _uiState.update { it.copy(myVoiceBusy = false, projectFeedback = err) }
                return@launch
            }
            val (wavPath, diag) = pair
            val nextStatus = when {
                targetProfile.modelPath != null && File(targetProfile.modelPath).exists() -> "TRAINED_RVC_READY"
                diag.verdict == "NOISY_OR_CLIPPED" -> "LOCAL_REFERENCE"
                else -> "VALIDATED_READY"
            }
            updateStudio { st ->
                st.copy(
                    userVoiceProfiles = st.userVoiceProfiles.map { prof ->
                        if (prof.id == targetProfile.id) {
                            prof.copy(
                                sampleKind = declaredKind,
                                recordingPaths = (prof.recordingPaths + wavPath).takeLast(12),
                                diagnostics = diag,
                                status = nextStatus,
                                updatedAt = System.currentTimeMillis(),
                            )
                        } else {
                            prof
                        }
                    },
                    activeVoiceProfileId = targetProfile.id,
                    myVoiceSession = st.myVoiceSession.copy(
                        activeVoiceProfileId = targetProfile.id,
                        statusNote = "Voice sample analyzed (${diag.verdict}): ${diag.summary}",
                    ),
                )
            }
            _uiState.update { it.copy(myVoiceBusy = false) }
        }
    }

    fun startMicRecording(): Boolean {
        if (_uiState.value.recordingActive) return true
        val recDir = StudioExportHelper.privateUserVoicesDir(app, activeOwnerScopeId())
        val outFile = File(recDir, "mic_capture_${System.currentTimeMillis()}.wav")
        val started = micCaptureHandle.start(
            context = app,
            outWavFile = outFile,
            onAmplitude = { amp ->
                _uiState.update { it.copy(micAmplitude = amp) }
            },
            onError = { err ->
                _uiState.update { it.copy(recordingActive = false, projectFeedback = err) }
            },
        )
        if (started) {
            activeRecordingFile = outFile
            _uiState.update { it.copy(recordingActive = true, micAmplitude = 0f) }
        }
        return started
    }

    fun stopMicRecordingAndSave(
        profileId: String?,
        declaredKind: VoiceSampleKind,
        asSessionOverdub: Boolean = false,
    ) {
        micCaptureHandle.stop()
        _uiState.update { it.copy(recordingActive = false, micAmplitude = 0f) }
        val file = activeRecordingFile ?: return
        activeRecordingFile = null
        if (!file.exists() || file.length() <= 44L) return

        if (asSessionOverdub) {
            finishOverdubRecording(file)
        } else {
            addVoiceSampleToProfile(profileId, Uri.fromFile(file), declaredKind)
        }
    }

    fun triggerProfileTrainingJob(profileId: String) {
        val scopeId = activeOwnerScopeId()
        val prof = _uiState.value.studio.userVoiceProfiles.find { it.id == profileId && it.ownerUid == scopeId } ?: return
        val files = prof.recordingPaths.map(::File).filter { it.exists() && it.length() > 44L }
        if (files.isEmpty()) {
            _uiState.update { it.copy(projectFeedback = "Record or upload at least one voice sample before training.") }
            return
        }
        val jobId = UUID.randomUUID().toString()
        val initialJob = StudioAsyncJob(
            id = jobId,
            kind = "TRAIN_VOICE",
            status = "RUNNING",
            progress = 0.25f,
            stageLabel = "Submitting validated samples to RVC training worker…",
        )
        updateStudioLocalOnly { st ->
            st.copy(
                studioJobs = (listOf(initialJob) + st.studioJobs).take(20),
                userVoiceProfiles = st.userVoiceProfiles.map { if (it.id == prof.id) it.copy(status = "TRAINING") else it },
            )
        }
        viewModelScope.launch {
            val privDir = File(StudioExportHelper.privateUserVoicesDir(app, scopeId), prof.id).apply { mkdirs() }
            val outPth = File(privDir, "${prof.id}_trained.pth")
            val outIndex = File(privDir, "${prof.id}_trained.index")
            val workerCfg = _uiState.value.studio.ownerWorkerConfig
            val res = rvcWorkerClient.trainVoiceModelViaWorker(
                profileName = prof.name,
                sampleFiles = files,
                sampleRateHz = prof.sampleRateHz,
                pitchMethod = prof.pitchMethod,
                config = workerCfg,
                outPthFile = outPth,
                outIndexFile = outIndex,
            )
            if (res.isSuccess) {
                val (pthFile, idxFile) = res.getOrThrow()
                updateStudioLocalOnly { st ->
                    st.copy(
                        userVoiceProfiles = st.userVoiceProfiles.map {
                            if (it.id == prof.id) {
                                it.copy(
                                    status = "TRAINED_RVC_READY",
                                    modelPath = pthFile.absolutePath,
                                    indexPath = idxFile?.absolutePath,
                                    updatedAt = System.currentTimeMillis(),
                                )
                            } else {
                                it
                            }
                        },
                        studioJobs = st.studioJobs.map {
                            if (it.id == jobId) it.copy(status = "COMPLETED", progress = 1f, stageLabel = "Trained RVC model stored privately.") else it
                        },
                    )
                }
            } else {
                val msg = res.exceptionOrNull()?.localizedMessage ?: "Training worker unavailable."
                updateStudioLocalOnly { st ->
                    st.copy(
                        userVoiceProfiles = st.userVoiceProfiles.map {
                            if (it.id == prof.id) it.copy(status = "VALIDATED_READY") else it
                        },
                        studioJobs = st.studioJobs.map {
                            if (it.id == jobId) it.copy(status = "FAILED", progress = 1f, stageLabel = msg, errorMessage = msg) else it
                        },
                    )
                }
            }
        }
    }

    // ---- 3. "MY VOICE IN THIS SONG" Pipeline ----
    fun loadMyVoiceSong(uri: Uri) {
        _uiState.update { it.copy(myVoiceBusy = true) }
        viewModelScope.launch {
            val loaded = withContext(Dispatchers.IO) {
                val projId = _uiState.value.studio.activeProjectId
                val songDir = StudioExportHelper.privateMyVoiceDir(app, projId)
                val destCopy = File(songDir, "source_song_input")
                val copied = StudioExportHelper.copyUriToPrivateFile(app, uri, destCopy)
                val sourceUri = if (copied && destCopy.length() > 0L) Uri.fromFile(destCopy).toString() else uri.toString()
                val meta = StudioAudioEngine.inspectSongMetadata(app, uri.toString())
                sourceUri to meta
            }
            val (sourceUri, meta) = loaded
            if (meta.fileSizeBytes > StudioAudioEngine.MAX_UPLOAD_BYTES) {
                _uiState.update {
                    it.copy(myVoiceBusy = false, projectFeedback = "Song exceeds 120 MB safe device processing limit.")
                }
                return@launch
            }
            updateStudio { st ->
                val note = if (meta.instrumentalOnly) {
                    "Instrumental track detected (low center-vocal energy). You can record your vocal overdub directly over this instrumental."
                } else {
                    "Song inspected: ${meta.fileName} (${meta.sampleRateHz} Hz, ${meta.durationMs / 1000}s). Step 2: Confirm rights to enable stem conversion."
                }
                st.copy(
                    myVoiceSession = MyVoiceSongSession(
                        songUri = sourceUri,
                        songMeta = meta,
                        rightsConfirmed = false,
                        rightsConfirmedAtUtc = null,
                        rightsProjectId = null,
                        activeVoiceProfileId = st.activeVoiceProfileId,
                        conversionSettings = st.myVoiceSession.conversionSettings,
                        selectedAuditionTrack = "ORIGINAL",
                        statusNote = note,
                    ),
                )
            }
            _uiState.update { it.copy(myVoiceBusy = false) }
        }
    }

    fun removeMyVoiceSong() {
        val projId = _uiState.value.studio.activeProjectId
        viewModelScope.launch(Dispatchers.IO) {
            StudioExportHelper.privateMyVoiceDir(app, projId).listFiles()?.forEach { runCatching { it.delete() } }
        }
        updateStudio { it.copy(myVoiceSession = MyVoiceSongSession()) }
    }

    fun setRightsConfirmed(confirmed: Boolean) {
        val nowUtc = if (confirmed) {
            SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }.format(Date())
        } else {
            null
        }
        updateStudio { st ->
            st.copy(
                myVoiceSession = st.myVoiceSession.copy(
                    rightsConfirmed = confirmed,
                    rightsConfirmedAtUtc = nowUtc,
                    rightsProjectId = if (confirmed) st.activeProjectId else null,
                ),
            )
        }
    }

    fun updateConversionSettings(transform: (RvcConversionSettings) -> RvcConversionSettings) {
        updateStudio { st ->
            st.copy(
                myVoiceSession = st.myVoiceSession.copy(
                    conversionSettings = transform(st.myVoiceSession.conversionSettings),
                ),
            )
        }
    }

    fun saveRvcPreset(name: String) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        val preset = RvcPreset(
            id = UUID.randomUUID().toString(),
            name = clean,
            settings = _uiState.value.studio.myVoiceSession.conversionSettings,
        )
        updateStudioLocalOnly { st -> st.copy(rvcPresets = (listOf(preset) + st.rvcPresets).take(16)) }
    }

    fun applyRvcPreset(presetId: String) {
        val p = _uiState.value.studio.rvcPresets.find { it.id == presetId } ?: return
        updateConversionSettings { p.settings }
    }

    fun selectAuditionTrack(trackKey: String) {
        updateStudio { st ->
            st.copy(myVoiceSession = st.myVoiceSession.copy(selectedAuditionTrack = trackKey))
        }
    }

    fun runMyVoiceSongPipeline() {
        if (_uiState.value.myVoiceBusy) return
        val st = _uiState.value.studio
        val session = st.myVoiceSession
        val songUri = session.songUri ?: run {
            _uiState.update { it.copy(projectFeedback = "Step 1: Upload a song first.") }
            return
        }
        if (!session.rightsConfirmed) {
            _uiState.update { it.copy(projectFeedback = "Step 2: Please check the rights & permission confirmation box first.") }
            return
        }

        val scopeId = activeOwnerScopeId()
        val profileId = session.activeVoiceProfileId ?: st.activeVoiceProfileId
        val activeProfile = st.userVoiceProfiles.firstOrNull { it.id == profileId && it.ownerUid == scopeId }
        val settings = session.conversionSettings
        val workerCfg = st.ownerWorkerConfig

        val jobId = UUID.randomUUID().toString()
        val runningJob = StudioAsyncJob(
            id = jobId,
            kind = "CONVERT_VOICE",
            status = "RUNNING",
            progress = 0.12f,
            stageLabel = "Preparing song & stem cache…",
        )
        updateStudio { cur ->
            cur.copy(
                studioJobs = (listOf(runningJob) + cur.studioJobs).take(20),
                myVoiceSession = cur.myVoiceSession.copy(activeJobId = jobId, statusNote = runningJob.stageLabel),
            )
        }
        _uiState.update { it.copy(myVoiceBusy = true) }

        viewModelScope.launch {
            try {
                val outDir = StudioExportHelper.privateMyVoiceDir(app, st.activeProjectId)
                val cacheKey = "${songUri}_${settings.separationQuality}".hashCode().toString()
                var instFile = session.cachedInstrumentalPath?.let(::File)?.takeIf {
                    session.cachedSourceSongHash == cacheKey && it.exists()
                }
                var voxFile = session.cachedOriginalVocalsPath?.let(::File)?.takeIf {
                    session.cachedSourceSongHash == cacheKey && it.exists()
                }
                var drumsPath: String? = session.cachedDrumsPath
                var bassPath: String? = session.cachedBassPath
                var otherPath: String? = session.cachedOtherPath
                var harmonyVocalsPath: String? = null
                var sepEngine = session.separationEngineLabel

                if (instFile == null || voxFile == null) {
                    val nextInst = File(outDir, "instrumental.wav")
                    val nextVox = File(outDir, "original_vocals.wav")
                    val workerSourceFile = File(outDir, "source_song_input").takeIf { it.exists() }
                    val remoteSep = if (workerSourceFile != null && rvcWorkerClient.isValidWorkerUrl(workerCfg.workerUrl)) {
                        updateJobProgress(jobId, 0.30f, "Separating stems via Demucs neural worker…")
                        rvcWorkerClient.separateSongViaWorker(workerSourceFile, settings.separationQuality, workerCfg, nextInst, nextVox)
                    } else {
                        Result.failure(IllegalStateException("Worker offline"))
                    }
                    if (remoteSep.isSuccess) {
                        val sr = remoteSep.getOrThrow()
                        instFile = sr.instrumentalFile
                        voxFile = sr.vocalsFile
                        sepEngine = sr.engineLabel
                    } else {
                        updateJobProgress(jobId, 0.35f, "Running on-device DSP stem isolation (${settings.separationQuality})…")
                        val fourPaths = withContext(Dispatchers.IO) {
                            val decoded = StudioAudioEngine.decodeAudioToPcm(app, songUri, maxSeconds = 480)
                            val stems = StudioAudioEngine.separateMidSideDsp(decoded.samples, decoded.sampleRateHz, decoded.channels)
                            StudioAudioEngine.writeStereoWav(stems.instrumentalStereo, decoded.sampleRateHz, nextInst)
                            StudioAudioEngine.writeStereoWav(stems.vocalsStereo, decoded.sampleRateHz, nextVox)
                            if (settings.separationQuality == "Ultra (4-Stem)") {
                                val four = StudioAudioEngine.separateFourStemsDsp(decoded.samples, decoded.sampleRateHz, decoded.channels)
                                val df = File(outDir, "stem_drums.wav")
                                val bf = File(outDir, "stem_bass.wav")
                                val of = File(outDir, "stem_other.wav")
                                StudioAudioEngine.writeStereoWav(four.drumsStereo, decoded.sampleRateHz, df)
                                StudioAudioEngine.writeStereoWav(four.bassStereo, decoded.sampleRateHz, bf)
                                StudioAudioEngine.writeStereoWav(four.otherStereo, decoded.sampleRateHz, of)
                                Triple(df.absolutePath, bf.absolutePath, of.absolutePath)
                            } else {
                                null
                            }
                        }
                        if (fourPaths != null) {
                            drumsPath = fourPaths.first
                            bassPath = fourPaths.second
                            otherPath = fourPaths.third
                        }
                        instFile = nextInst
                        voxFile = nextVox
                        sepEngine = if (settings.separationQuality == "Ultra (4-Stem)") {
                            "On-Device 4-Stem DSP Split (Vocals / Drums / Bass / Other)"
                        } else {
                            "On-Device DSP Mid/Side Isolation (Fallback — connect free Demucs HTTPS worker for neural stems)"
                        }
                    }
                } else {
                    updateJobProgress(jobId, 0.45f, "Reusing cached stems cleanly…")
                }

                val resolvedInstFile = instFile ?: throw IllegalStateException("Instrumental stem missing.")
                val resolvedVoxFile = voxFile ?: throw IllegalStateException("Vocal stem missing.")

                // Stage 2: Voice conversion (Worker RVC > Overdub > Applio Pre-Clean + DSP Pitch)
                updateJobProgress(jobId, 0.62f, "Applying vocal conversion (${settings.pitchMethod} / ${settings.embedder})…")
                val convertedFile = File(outDir, "converted_vocals.wav")
                var convEngine = ""

                val modelFile = activeProfile?.modelPath?.let(::File)?.takeIf { it.exists() }
                val indexFile = activeProfile?.indexPath?.let(::File)?.takeIf { it.exists() }
                val refFile = activeProfile?.recordingPaths?.firstOrNull()?.let(::File)?.takeIf { it.exists() }
                val canCallRvcWorker = rvcWorkerClient.isValidWorkerUrl(workerCfg.workerUrl) && (modelFile != null || refFile != null)

                val remoteConv = if (canCallRvcWorker) {
                    rvcWorkerClient.convertVocalsViaWorker(
                        isolatedVocalFile = resolvedVoxFile,
                        modelFile = modelFile,
                        indexFile = indexFile,
                        referenceSampleFile = refFile,
                        settings = settings,
                        config = workerCfg,
                        outConvertedWav = convertedFile,
                    )
                } else {
                    Result.failure(IllegalStateException("Neural RVC HTTPS worker offline"))
                }

                if (remoteConv.isSuccess) {
                    convEngine = "Neural RVC Worker (${settings.pitchMethod} · ${settings.embedder})"
                } else {
                    val overdub = session.cachedOverdubVocalPath?.let(::File)?.takeIf { it.exists() }
                    withContext(Dispatchers.IO) {
                        val srcToPolish = overdub ?: resolvedVoxFile
                        val voxPcm = StudioAudioEngine.decodeAudioToPcm(app, Uri.fromFile(srcToPolish).toString(), maxSeconds = 480)
                        val polished = StudioAudioEngine.processVocalDsp(
                            samples = voxPcm.samples,
                            sampleRateHz = voxPcm.sampleRateHz,
                            channels = voxPcm.channels,
                            noiseReduction = settings.noiseReduction,
                            vocalClarity = settings.vocalClarity,
                            pitchSemitones = settings.pitchSemitones,
                            deEss = settings.deEss,
                            deReverb = settings.deReverb,
                            autoPitchScaleKey = settings.autoPitchKey,
                        )
                        StudioAudioEngine.writeStereoWav(polished, voxPcm.sampleRateHz, convertedFile)
                    }
                    convEngine = if (overdub != null) {
                        "User Vocal Overdub Mix (Applio De-Ess / De-Reverb Polish)"
                    } else {
                        "On-Device Applio Polish + Pitch Preview — Connect free Colab/Applio RVC HTTPS Worker (in Owner Settings) or record your Vocal Overdub for full timbre replacement"
                    }
                }

                // Stage 2B: Controlla Voice Harmony Stack & Dual-Voice Blend
                val secBlendFile = settings.secondaryBlendProfileId
                    ?.let { secId -> st.userVoiceProfiles.firstOrNull { it.id == secId }?.recordingPaths?.firstOrNull() }
                    ?.let(::File)
                    ?.takeIf { it.exists() }
                if (settings.harmonyMode != "Off" || secBlendFile != null) {
                    updateJobProgress(jobId, 0.74f, "Rendering ${settings.harmonyMode} harmonies & voice blend…")
                    withContext(Dispatchers.IO) {
                        val convPcm = StudioAudioEngine.decodeAudioToPcm(app, Uri.fromFile(convertedFile).toString(), maxSeconds = 480)
                        val secSamples = secBlendFile?.let { f ->
                            runCatching {
                                StudioAudioEngine.decodeAudioToPcm(app, Uri.fromFile(f).toString(), maxSeconds = 120).samples
                            }.getOrNull()
                        }
                        val harmonized = StudioAudioEngine.renderHarmonyAndBlendDsp(
                            leadSamples = convPcm.samples,
                            sampleRateHz = convPcm.sampleRateHz,
                            channels = convPcm.channels,
                            harmonyMode = settings.harmonyMode,
                            harmonyMix = settings.harmonyMix,
                            secondarySamples = secSamples,
                            secondaryBlendRatio = settings.secondaryBlendRatio,
                        )
                        val harmFile = File(outDir, "harmony_vocals.wav")
                        StudioAudioEngine.writeStereoWav(harmonized, convPcm.sampleRateHz, harmFile)
                        StudioAudioEngine.writeStereoWav(harmonized, convPcm.sampleRateHz, convertedFile)
                        harmonyVocalsPath = harmFile.absolutePath
                    }
                    convEngine = "$convEngine + ${settings.harmonyMode}"
                }

                // Stage 3: Master blend render (Instrumental + Converted Vocal)
                updateJobProgress(jobId, 0.85f, "Rendering aligned master mix & exporting ${settings.outputFormat}…")
                val finalMixWav = File(outDir, "final_mix.wav")
                val finalMixM4a = if (settings.outputFormat == "M4A_AAC") File(outDir, "final_mix.m4a") else null
                val clips = listOf(
                    MixTimelineClip("clip_inst", "INSTRUMENTAL", "Instrumental", Uri.fromFile(resolvedInstFile).toString()),
                    MixTimelineClip("clip_vox", "VOCAL", "Lead Vocal", Uri.fromFile(convertedFile).toString()),
                )
                val renderRes = withContext(Dispatchers.IO) {
                    StudioAudioEngine.renderMultitrackMix(
                        context = app,
                        clips = clips,
                        qRange = st.qRange,
                        effects = st.mixEffects,
                        outputWavFile = finalMixWav,
                        outputM4aFile = finalMixM4a,
                        bitDepth24 = settings.outputFormat == "WAV_24",
                    )
                }

                updateStudio { cur ->
                    cur.copy(
                        studioJobs = cur.studioJobs.map {
                            if (it.id == jobId) it.copy(status = "COMPLETED", progress = 1f, stageLabel = "Complete") else it
                        },
                        myVoiceSession = cur.myVoiceSession.copy(
                            cachedSourceSongHash = cacheKey,
                            cachedInstrumentalPath = resolvedInstFile.absolutePath,
                            cachedOriginalVocalsPath = resolvedVoxFile.absolutePath,
                            cachedConvertedVocalsPath = convertedFile.absolutePath,
                            cachedFinalMixPath = renderRes.wavFile.absolutePath,
                            cachedDrumsPath = drumsPath,
                            cachedBassPath = bassPath,
                            cachedOtherPath = otherPath,
                            cachedHarmonyVocalsPath = harmonyVocalsPath,
                            separationEngineLabel = sepEngine,
                            conversionEngineLabel = convEngine,
                            selectedAuditionTrack = "FINAL_MIX",
                            statusNote = "Ready! $convEngine · LUFS ${"%.1f".format(renderRes.integratedLufs)}",
                        ),
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val err = e.localizedMessage ?: "Audio pipeline failed."
                updateStudio { cur ->
                    cur.copy(
                        studioJobs = cur.studioJobs.map {
                            if (it.id == jobId) it.copy(status = "FAILED", errorMessage = err, stageLabel = err) else it
                        },
                        myVoiceSession = cur.myVoiceSession.copy(statusNote = "Error: $err"),
                    )
                }
            } finally {
                _uiState.update { it.copy(myVoiceBusy = false) }
            }
        }
    }

    private fun finishOverdubRecording(overdubFile: File) {
        viewModelScope.launch {
            val st = _uiState.value.studio
            val session = st.myVoiceSession
            val outDir = StudioExportHelper.privateMyVoiceDir(app, st.activeProjectId)
            val instSource = session.cachedInstrumentalPath?.let { Uri.fromFile(File(it)).toString() }
                ?: session.songUri
                ?: return@launch
            val finalMixWav = File(outDir, "final_mix_overdub.wav")
            val settings = session.conversionSettings
            val res = withContext(Dispatchers.IO) {
                val voxPcm = StudioAudioEngine.decodeAudioToPcm(app, Uri.fromFile(overdubFile).toString(), maxSeconds = 480)
                val mono = StudioAudioEngine.toMono(voxPcm.samples, voxPcm.channels)
                val diag = StudioAudioEngine.analyzeVoiceSample(mono, voxPcm.sampleRateHz, VoiceSampleKind.SINGING)
                val polishedStereo = StudioAudioEngine.processVocalDsp(
                    samples = voxPcm.samples,
                    sampleRateHz = voxPcm.sampleRateHz,
                    channels = voxPcm.channels,
                    noiseReduction = settings.noiseReduction,
                    vocalClarity = settings.vocalClarity,
                    pitchSemitones = settings.pitchSemitones,
                    deEss = settings.deEss,
                    deReverb = settings.deReverb,
                    autoPitchScaleKey = settings.autoPitchKey,
                )
                val polishedFile = File(outDir, "overdub_polished.wav")
                StudioAudioEngine.writeStereoWav(polishedStereo, voxPcm.sampleRateHz, polishedFile)
                val clips = listOf(
                    MixTimelineClip("ov_inst", "INSTRUMENTAL", "Backing Track", instSource),
                    MixTimelineClip("ov_vox", "OVERDUB", "Your Overdub", Uri.fromFile(polishedFile).toString()),
                )
                val mix = StudioAudioEngine.renderMultitrackMix(app, clips, st.qRange, st.mixEffects, finalMixWav)
                Triple(polishedFile.absolutePath, mix.wavFile.absolutePath, diag)
            }
            updateStudio { cur ->
                cur.copy(
                    myVoiceSession = cur.myVoiceSession.copy(
                        cachedOverdubVocalPath = res.first,
                        cachedFinalMixPath = res.second,
                        conversionEngineLabel = "User Vocal Overdub Mix (${res.third.verdict})",
                        selectedAuditionTrack = "FINAL_MIX",
                        statusNote = "Overdub recorded & mixed! ${res.third.summary}",
                    ),
                )
            }
        }
    }

    private fun updateJobProgress(jobId: String, progress: Float, stageLabel: String) {
        updateStudioLocalOnly { cur ->
            cur.copy(
                studioJobs = cur.studioJobs.map {
                    if (it.id == jobId) it.copy(progress = progress, stageLabel = stageLabel, updatedAt = System.currentTimeMillis()) else it
                },
                myVoiceSession = cur.myVoiceSession.copy(statusNote = stageLabel),
            )
        }
    }

    // ---- 4. Full Song Creation + Original Titles + Gemini Image Cover Art & Editor ----
    fun updateSongSpec(transform: (SongCreationSpec) -> SongCreationSpec) {
        val nextSpec = transform(_uiState.value.studio.songSpec)
        val clampedBpm = nextSpec.bpm.coerceIn(55, 200)
        BeatEnergyEngine.setBpm(clampedBpm)
        updateStudio { it.copy(songSpec = nextSpec.copy(bpm = clampedBpm), bpm = clampedBpm) }
    }

    fun generateFullSongWithBuddy() {
        if (_uiState.value.songConceptBusy) return
        val st = _uiState.value.studio
        _uiState.update {
            it.copy(
                songConceptBusy = true,
                createStatus = "Buddy is composing original title, direction & full song via Gemini…",
                buddyStatus = BuddyStatus.WORKING,
            )
        }
        viewModelScope.launch {
            try {
                val sysInstruction = thinkingEngine.buildSystemInstruction(
                    userQuery = "original songwriting ${st.songSpec.genre} ${st.songSpec.mood} ${st.brief}",
                    redThinkingEnabled = st.ownerSecurity.redThinkingEnabled,
                    projectName = activeProjectName(),
                    projectSummary = currentProjectSummary(st),
                )
                val existingTitles = (st.projects.map { it.title } + st.coverVersions.map { it.titleOverlay }).distinct()
                val concept = aiRepo.generateSongConcept(
                    systemInstruction = sysInstruction,
                    spec = st.songSpec,
                    existingBrief = st.brief,
                    existingTitles = existingTitles,
                )
                val artifact = StudioArtifact(
                    id = UUID.randomUUID().toString(),
                    title = concept.title,
                    kind = "song_concept",
                    provider = "Buddy (${concept.modelUsed})",
                    contentText = "${concept.brief}\n\n${concept.lyrics}",
                )
                updateStudio { cur ->
                    val updatedCovers = cur.coverVersions.map { cv ->
                        if (cv.id == cur.activeCoverVersionId) cv.copy(titleOverlay = concept.title) else cv
                    }
                    cur.copy(
                        title = concept.title,
                        brief = concept.brief,
                        lyrics = concept.lyrics,
                        direction = concept.coverPrompt.ifBlank { cur.direction },
                        coverVersions = updatedCovers,
                        artifacts = (listOf(artifact) + cur.artifacts).take(30),
                    )
                }
                _uiState.update {
                    it.copy(
                        songConceptBusy = false,
                        createStatus = "Created \"${concept.title}\" (${concept.modelUsed}) — unique title synced.",
                        buddyStatus = BuddyStatus.SUCCESS,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        songConceptBusy = false,
                        createStatus = "Song generation failed: ${e.localizedMessage ?: "error"}",
                        buddyStatus = BuddyStatus.ERROR,
                    )
                }
            }
        }
    }

    fun regenerateSectionWithBuddy(sectionName: String) {
        if (_uiState.value.createBusy) return
        val st = _uiState.value.studio
        _uiState.update { it.copy(createBusy = true, createStatus = "Refreshing [$sectionName] variation…") }
        viewModelScope.launch {
            try {
                val sysInstruction = thinkingEngine.buildSystemInstruction(
                    userQuery = "rewrite song section $sectionName ${st.title}",
                    redThinkingEnabled = st.ownerSecurity.redThinkingEnabled,
                    projectName = activeProjectName(),
                    projectSummary = currentProjectSummary(st),
                )
                val res = aiRepo.regenerateSongSection(
                    systemInstruction = sysInstruction,
                    sectionName = sectionName,
                    spec = st.songSpec,
                    fullLyrics = st.lyrics,
                    brief = st.brief,
                )
                val replacement = res.text.trim()
                val headerPattern = Regex("""\[${Regex.escape(sectionName)}\][\s\S]*?(?=\n\[|$)""", RegexOption.IGNORE_CASE)
                val updatedLyrics = if (headerPattern.containsMatchIn(st.lyrics)) {
                    st.lyrics.replace(headerPattern, replacement)
                } else {
                    "${st.lyrics.trim()}\n\n$replacement".trim()
                }
                updateStudio { it.copy(lyrics = updatedLyrics) }
                _uiState.update { it.copy(createBusy = false, createStatus = "Updated [$sectionName] via ${res.modelUsed}.") }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(createBusy = false, createStatus = "Section update failed: ${e.localizedMessage}") }
            }
        }
    }

    fun extendSongWithBuddy() {
        if (_uiState.value.createBusy) return
        val st = _uiState.value.studio
        if (st.lyrics.isBlank()) {
            generateFullSongWithBuddy()
            return
        }
        _uiState.update { it.copy(createBusy = true, createStatus = "Extending song with Verse 3 & climax outro…") }
        viewModelScope.launch {
            try {
                val sysInstruction = thinkingEngine.buildSystemInstruction(
                    userQuery = "extend song continuation ${st.title} ${st.songSpec.genre}",
                    redThinkingEnabled = st.ownerSecurity.redThinkingEnabled,
                    projectName = activeProjectName(),
                    projectSummary = currentProjectSummary(st),
                )
                val res = aiRepo.extendSongLyrics(
                    systemInstruction = sysInstruction,
                    spec = st.songSpec,
                    existingLyrics = st.lyrics,
                    brief = st.brief,
                )
                val appended = "${st.lyrics.trim()}\n\n${res.text.trim()}"
                updateStudio { it.copy(lyrics = appended) }
                _uiState.update {
                    it.copy(
                        createBusy = false,
                        createStatus = "Extended song cleanly via ${res.modelUsed}.",
                        buddyStatus = BuddyStatus.SUCCESS,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        createBusy = false,
                        createStatus = "Extend failed: ${e.localizedMessage}",
                    )
                }
            }
        }
    }

    fun generateCoverArtWithGemini(customVisualPrompt: String = "") {
        if (_uiState.value.coverArtBusy) return
        val st = _uiState.value.studio
        _uiState.update {
            it.copy(
                coverArtBusy = true,
                coverArtError = null,
                createStatus = "Generating 1:1 album art…",
            )
        }
        viewModelScope.launch {
            try {
                val bmp = aiRepo.generateCoverArtBitmap(
                    title = st.title,
                    lyricsOrBrief = st.lyrics.ifBlank { st.brief },
                    visualDirection = customVisualPrompt.ifBlank { st.direction },
                )
                val version = withContext(Dispatchers.IO) {
                    val outFile = File(StudioExportHelper.privateCoverDir(app), "cover_${System.currentTimeMillis()}.png")
                    outFile.outputStream().use { fos -> bmp.compress(Bitmap.CompressFormat.PNG, 96, fos) }
                    CoverArtVersion(
                        id = UUID.randomUUID().toString(),
                        titleOverlay = st.title.ifBlank { "Untitled Track" },
                        subtitleOverlay = st.profile.displayName.ifBlank { "Independent Creator" },
                        imagePath = outFile.absolutePath,
                        promptUsed = customVisualPrompt.ifBlank { st.direction.ifBlank { st.title } },
                    )
                }
                updateStudio { cur ->
                    cur.copy(
                        coverVersions = (listOf(version) + cur.coverVersions).take(12),
                        activeCoverVersionId = version.id,
                    )
                }
                _uiState.update {
                    it.copy(coverArtBusy = false, coverArtError = null, createStatus = "Generated 1:1 cover artwork!")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val msg = e.localizedMessage ?: "Cover image generation failed."
                _uiState.update {
                    it.copy(coverArtBusy = false, coverArtError = msg, createStatus = "Cover art error: $msg")
                }
            }
        }
    }

    fun remixActiveCoverWithGemini(editInstruction: String) {
        if (_uiState.value.coverArtBusy) return
        val st = _uiState.value.studio
        val active = st.coverVersions.firstOrNull { it.id == st.activeCoverVersionId } ?: st.coverVersions.firstOrNull()
        if (active == null) {
            generateCoverArtWithGemini(editInstruction)
            return
        }
        _uiState.update { it.copy(coverArtBusy = true, coverArtError = null) }
        viewModelScope.launch {
            try {
                val srcBmp = withContext(Dispatchers.IO) {
                    android.graphics.BitmapFactory.decodeFile(active.imagePath)
                } ?: throw IllegalStateException("Active cover bitmap could not be loaded.")
                val remixed = aiRepo.remixCoverArtBitmap(srcBmp, editInstruction)
                val nextVer = withContext(Dispatchers.IO) {
                    val outFile = File(StudioExportHelper.privateCoverDir(app), "cover_${System.currentTimeMillis()}.png")
                    outFile.outputStream().use { fos -> remixed.compress(Bitmap.CompressFormat.PNG, 96, fos) }
                    active.copy(
                        id = UUID.randomUUID().toString(),
                        imagePath = outFile.absolutePath,
                        promptUsed = editInstruction,
                        createdAt = System.currentTimeMillis(),
                    )
                }
                updateStudio { cur ->
                    cur.copy(
                        coverVersions = (listOf(nextVer) + cur.coverVersions).take(12),
                        activeCoverVersionId = nextVer.id,
                    )
                }
                _uiState.update { it.copy(coverArtBusy = false, createStatus = "Saved remixed cover art version.") }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val msg = e.localizedMessage ?: "Cover remix failed."
                _uiState.update { it.copy(coverArtBusy = false, coverArtError = msg) }
            }
        }
    }

    fun importCustomCoverImage(uri: Uri) {
        viewModelScope.launch {
            val st = _uiState.value.studio
            val ver = withContext(Dispatchers.IO) {
                val bmp = ImageDecodeHelper.loadDownsampledBitmap(app, uri.toString()) ?: return@withContext null
                val outFile = File(StudioExportHelper.privateCoverDir(app), "cover_custom_${System.currentTimeMillis()}.png")
                outFile.outputStream().use { fos -> bmp.compress(Bitmap.CompressFormat.PNG, 96, fos) }
                CoverArtVersion(
                    id = UUID.randomUUID().toString(),
                    titleOverlay = st.title.ifBlank { "Untitled Track" },
                    subtitleOverlay = st.profile.displayName.ifBlank { "Independent Creator" },
                    imagePath = outFile.absolutePath,
                    promptUsed = "Custom uploaded device image",
                )
            } ?: run {
                _uiState.update { it.copy(coverArtError = "Could not decode selected image.") }
                return@launch
            }
            updateStudio { cur ->
                cur.copy(
                    coverVersions = (listOf(ver) + cur.coverVersions).take(12),
                    activeCoverVersionId = ver.id,
                )
            }
            _uiState.update { it.copy(coverArtError = null, createStatus = "Imported custom cover photo.") }
        }
    }

    fun selectCoverVersion(versionId: String) {
        updateStudio { it.copy(activeCoverVersionId = versionId) }
    }

    fun updateActiveCoverOverlay(transform: (CoverArtVersion) -> CoverArtVersion) {
        updateStudio { st ->
            val targetId = st.activeCoverVersionId ?: st.coverVersions.firstOrNull()?.id ?: return@updateStudio st
            st.copy(
                coverVersions = st.coverVersions.map { cv ->
                    if (cv.id == targetId) transform(cv) else cv
                },
            )
        }
    }

    // ---- 5. Multitrack Audio Editor & Mastering Export ----
    fun loadSessionStemsIntoMixClips() {
        viewModelScope.launch {
            val st = _uiState.value.studio
            val candidates = buildList {
                st.myVoiceSession.cachedInstrumentalPath?.takeIf { File(it).exists() }?.let {
                    add("INSTRUMENTAL" to ("Instrumental" to Uri.fromFile(File(it)).toString()))
                }
                (st.myVoiceSession.cachedConvertedVocalsPath ?: st.myVoiceSession.cachedOverdubVocalPath)
                    ?.takeIf { File(it).exists() }
                    ?.let { add("VOCAL" to ("Lead Vocal" to Uri.fromFile(File(it)).toString())) }
                if (isEmpty() && !st.audioUri.isNullOrBlank()) {
                    add("STEM" to ((st.audioName ?: "Main Track") to st.audioUri))
                }
            }
            val clips = withContext(Dispatchers.IO) {
                candidates.map { (lane, pair) ->
                    val meta = StudioAudioEngine.inspectSongMetadata(app, pair.second)
                    MixTimelineClip(
                        id = UUID.randomUUID().toString(),
                        lane = lane,
                        name = pair.first,
                        sourcePathOrUri = pair.second,
                        durationMs = meta.durationMs,
                        trimEndMs = meta.durationMs,
                    )
                }
            }
            if (clips.isNotEmpty()) {
                updateStudio { it.copy(mixClips = clips) }
            }
        }
    }

    fun addMixClipFromUri(uri: Uri, name: String, lane: String = "STEM") {
        viewModelScope.launch {
            val meta = withContext(Dispatchers.IO) {
                StudioAudioEngine.inspectSongMetadata(app, uri.toString())
            }
            val clip = MixTimelineClip(
                id = UUID.randomUUID().toString(),
                lane = lane,
                name = name,
                sourcePathOrUri = uri.toString(),
                durationMs = meta.durationMs,
                trimEndMs = meta.durationMs,
            )
            updateStudio { it.copy(mixClips = (it.mixClips + clip).take(12)) }
        }
    }

    fun updateMixClip(clipId: String, transform: (MixTimelineClip) -> MixTimelineClip) {
        updateStudio { st ->
            st.copy(mixClips = st.mixClips.map { if (it.id == clipId) transform(it) else it })
        }
    }

    fun splitMixClipAtMidpoint(clipId: String) {
        updateStudio { st ->
            val target = st.mixClips.find { it.id == clipId } ?: return@updateStudio st
            val effectiveEnd = if (target.trimEndMs > target.trimStartMs) target.trimEndMs else target.durationMs
            val span = (effectiveEnd - target.trimStartMs).coerceAtLeast(0L)
            if (span < 1000L) return@updateStudio st
            val splitPoint = target.trimStartMs + span / 2L
            val partA = target.copy(name = "${target.name} (A)", trimEndMs = splitPoint)
            val partB = target.copy(
                id = UUID.randomUUID().toString(),
                name = "${target.name} (B)",
                trimStartMs = splitPoint,
                trimEndMs = effectiveEnd,
                timelineOffsetMs = target.timelineOffsetMs + (span / 2L),
            )
            val updated = st.mixClips.flatMap { if (it.id == clipId) listOf(partA, partB) else listOf(it) }
            st.copy(mixClips = updated.take(16))
        }
    }

    fun removeMixClip(clipId: String) {
        updateStudio { st -> st.copy(mixClips = st.mixClips.filterNot { it.id == clipId }) }
    }

    fun updateMixEffects(transform: (MixMasteringEffects) -> MixMasteringEffects) {
        updateStudio { st -> st.copy(mixEffects = transform(st.mixEffects)) }
    }

    fun renderMasterMixAndSave(bitDepth24: Boolean = false, exportM4a: Boolean = true) {
        if (_uiState.value.activeMixRenderBusy) return
        val st = _uiState.value.studio
        val clips = st.mixClips.ifEmpty {
            val fallbackUri = st.audioUri
            if (!fallbackUri.isNullOrBlank()) {
                listOf(MixTimelineClip(UUID.randomUUID().toString(), "STEM", st.audioName ?: "Main Audio", fallbackUri))
            } else {
                emptyList()
            }
        }
        if (clips.isEmpty()) {
            _uiState.update { it.copy(projectFeedback = "Add at least one clip or track before rendering master output.") }
            return
        }
        _uiState.update { it.copy(activeMixRenderBusy = true) }
        viewModelScope.launch {
            try {
                val outDir = StudioExportHelper.exportDir(app)
                val safeTitle = st.title.ifBlank { activeProjectName() }.replace(Regex("[^A-Za-z0-9_-]"), "_").take(28)
                val wavFile = File(outDir, "${safeTitle}_master.wav")
                val m4aFile = if (exportM4a) File(outDir, "${safeTitle}_master.m4a") else null
                val res = withContext(Dispatchers.IO) {
                    StudioAudioEngine.renderMultitrackMix(
                        context = app,
                        clips = clips,
                        qRange = st.qRange,
                        effects = st.mixEffects,
                        outputWavFile = wavFile,
                        outputM4aFile = m4aFile,
                        bitDepth24 = bitDepth24,
                    )
                }
                updateStudio { cur ->
                    cur.copy(
                        mixEffects = cur.mixEffects.copy(
                            lastMeasuredLufs = res.integratedLufs,
                            lastMeasuredTruePeakDb = res.truePeakDb,
                            lastRenderedWavPath = res.wavFile.absolutePath,
                            lastRenderedM4aPath = res.m4aFile?.absolutePath,
                        ),
                    )
                }
                _uiState.update {
                    it.copy(
                        activeMixRenderBusy = false,
                        projectFeedback = "Rendered master (${"%.1f".format(res.integratedLufs)} LUFS · Peak ${"%.1f".format(res.truePeakDb)} dBTP).",
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        activeMixRenderBusy = false,
                        projectFeedback = "Master render failed: ${e.localizedMessage}",
                    )
                }
            }
        }
    }

    /**
     * BandLab-grade 4-Stem Splitter directly inside MixScreen.
     * Splits active project audio into isolated Vocals, Drums, Bass, and Other stems and loads all 4 onto mixClips.
     */
    fun splitTrackIntoFourMixStems() {
        if (_uiState.value.activeMixRenderBusy) return
        val st = _uiState.value.studio
        val sourceUri = st.audioUri ?: st.myVoiceSession.songUri ?: run {
            _uiState.update { it.copy(projectFeedback = "Upload an audio track first before splitting 4 stems.") }
            return
        }
        _uiState.update { it.copy(activeMixRenderBusy = true, projectFeedback = "Splitting into 4 stems (Vocals / Drums / Bass / Other)…") }
        viewModelScope.launch {
            try {
                val outDir = StudioExportHelper.privateMyVoiceDir(app, st.activeProjectId)
                val result = withContext(Dispatchers.IO) {
                    val decoded = StudioAudioEngine.decodeAudioToPcm(app, sourceUri, maxSeconds = 480)
                    val four = StudioAudioEngine.separateFourStemsDsp(decoded.samples, decoded.sampleRateHz, decoded.channels)
                    val voxFile = File(outDir, "stem_vocals.wav")
                    val drumFile = File(outDir, "stem_drums.wav")
                    val bassFile = File(outDir, "stem_bass.wav")
                    val otherFile = File(outDir, "stem_other.wav")
                    StudioAudioEngine.writeStereoWav(four.vocalsStereo, decoded.sampleRateHz, voxFile)
                    StudioAudioEngine.writeStereoWav(four.drumsStereo, decoded.sampleRateHz, drumFile)
                    StudioAudioEngine.writeStereoWav(four.bassStereo, decoded.sampleRateHz, bassFile)
                    StudioAudioEngine.writeStereoWav(four.otherStereo, decoded.sampleRateHz, otherFile)

                    val clips = listOf(
                        "VOCAL" to ("Vocals Stem" to voxFile),
                        "DRUMS" to ("Drums Stem" to drumFile),
                        "BASS" to ("Bass Stem" to bassFile),
                        "OTHER" to ("Other / Synth Stem" to otherFile),
                    ).map { (lane, pair) ->
                        val uri = Uri.fromFile(pair.second).toString()
                        MixTimelineClip(
                            id = UUID.randomUUID().toString(),
                            lane = lane,
                            name = pair.first,
                            sourcePathOrUri = uri,
                            durationMs = decoded.durationMs,
                            trimEndMs = decoded.durationMs,
                        )
                    }
                    Pair(clips, Triple(drumFile.absolutePath, bassFile.absolutePath, otherFile.absolutePath) to voxFile.absolutePath)
                }
                val (clips, paths) = result
                val (stemTriple, voxPath) = paths
                updateStudio { cur ->
                    cur.copy(
                        mixClips = clips,
                        myVoiceSession = cur.myVoiceSession.copy(
                            cachedOriginalVocalsPath = voxPath,
                            cachedDrumsPath = stemTriple.first,
                            cachedBassPath = stemTriple.second,
                            cachedOtherPath = stemTriple.third,
                            separationEngineLabel = "On-Device 4-Stem DSP Split (Vocals / Drums / Bass / Other)",
                        ),
                    )
                }
                _uiState.update {
                    it.copy(activeMixRenderBusy = false, projectFeedback = "Split 4 stems onto the Mix timeline (Vocals, Drums, Bass, Other)!")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(activeMixRenderBusy = false, projectFeedback = "4-stem split failed: ${e.localizedMessage}")
                }
            }
        }
    }

    /**
     * Native hardware-accelerated H.264 (.mp4) Music Video Exporter with Cover Art,
     * synchronized 32-band PCM spectrum bars, lyric overlay, and AAC audio muxing ($0 local compute).
     */
    fun exportMusicVideoMp4() {
        if (_uiState.value.videoExportBusy) return
        val st = _uiState.value.studio
        val audioSource = st.mixEffects.lastRenderedWavPath?.takeIf { File(it).exists() }?.let { Uri.fromFile(File(it)).toString() }
            ?: st.myVoiceSession.cachedFinalMixPath?.takeIf { File(it).exists() }?.let { Uri.fromFile(File(it)).toString() }
            ?: st.audioUri
            ?: st.myVoiceSession.songUri

        val activeCoverPath = (st.coverVersions.firstOrNull { it.id == st.activeCoverVersionId } ?: st.coverVersions.firstOrNull())
            ?.imagePath?.takeIf { File(it).exists() }

        _uiState.update {
            it.copy(
                videoExportBusy = true,
                videoExportProgress = 0.05f,
                videoStatus = "Rendering native H.264 .MP4 music video (${st.aspectRatio})…",
            )
        }

        viewModelScope.launch {
            val safeTitle = st.title.ifBlank { activeProjectName() }.replace(Regex("[^A-Za-z0-9_-]"), "_").take(28)
            val outMp4 = File(StudioExportHelper.exportDir(app), "${safeTitle}_video.mp4")
            val res = withContext(Dispatchers.IO) {
                StudioVideoExporter.renderMusicVideoMp4(
                    context = app,
                    title = st.title.ifBlank { activeProjectName() },
                    artistSubtitle = st.profile.displayName.ifBlank { "Independent Creator" },
                    lyrics = st.lyrics,
                    aspectRatio = st.aspectRatio,
                    coverImagePath = activeCoverPath,
                    audioSourceUriOrPath = audioSource,
                    outMp4File = outMp4,
                    onProgress = { prog ->
                        _uiState.update { it.copy(videoExportProgress = prog.coerceIn(0f, 1f)) }
                    },
                )
            }
            res.onSuccess { file ->
                updateStudio { it.copy(lastExportedVideoPath = file.absolutePath) }
                _uiState.update {
                    it.copy(
                        videoExportBusy = false,
                        videoExportProgress = 1f,
                        videoStatus = "Exported real H.264 .MP4 (${file.length() / 1024} KB). Ready to Save or Share!",
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        videoExportBusy = false,
                        videoExportProgress = 0f,
                        videoStatus = "MP4 export error: ${err.localizedMessage ?: "codec unavailable"}",
                    )
                }
            }
        }
    }
}
