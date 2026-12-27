package com.littleredbigstudio.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.littleredbigstudio.model.ProjectBackupEnvelope
import com.littleredbigstudio.model.StudioPersistedState
import com.littleredbigstudio.model.StudioProject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.IOException

private val Context.studioDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "little_reds_studio_prefs",
)

class StudioRepository(private val context: Context) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
    }

    private val stateKey = stringPreferencesKey("studio_state_v1")

    val stateFlow: Flow<StudioPersistedState> = context.studioDataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(androidx.datastore.preferences.core.emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs ->
            val raw = prefs[stateKey]
            val parsed = if (raw.isNullOrBlank()) {
                StudioPersistedState()
            } else {
                runCatching { json.decodeFromString<StudioPersistedState>(raw) }
                    .getOrDefault(StudioPersistedState())
            }
            ensureProjectNormalized(parsed)
        }

    suspend fun save(state: StudioPersistedState) {
        val normalized = ensureProjectNormalized(state)
        val encoded = json.encodeToString(normalized)
        context.studioDataStore.edit { prefs ->
            prefs[stateKey] = encoded
        }
    }

    fun exportProjectBackupJson(project: StudioProject): String =
        json.encodeToString(ProjectBackupEnvelope(project = project))

    fun importProjectBackupJson(rawJson: String): Result<StudioProject> = runCatching {
        val env = json.decodeFromString<ProjectBackupEnvelope>(rawJson)
        require(env.schemaVersion == 1) { "Unsupported backup schema version: ${env.schemaVersion}" }
        require(env.project.name.isNotBlank()) { "Backup project name is blank." }
        env.project
    }

    companion object {
        /** Ensures at least one isolated project exists and top-level mirrors match the active project. */
        fun ensureProjectNormalized(state: StudioPersistedState): StudioPersistedState {
            if (state.projects.isEmpty()) {
                val initial = StudioProject(
                    id = state.activeProjectId.ifBlank { "default-project" },
                    name = state.title.ifBlank { "My First Session" },
                    title = state.title,
                    brief = state.brief,
                    direction = state.direction,
                    lyrics = state.lyrics,
                    storyboard = state.storyboard,
                    storyboardScenes = state.storyboardScenes,
                    aspectRatio = state.aspectRatio,
                    sceneCount = state.sceneCount,
                    bpm = state.bpm,
                    audioName = state.audioName,
                    audioUri = state.audioUri,
                    referenceImageName = state.referenceImageName,
                    referenceImageUri = state.referenceImageUri,
                    sourceAudioName = state.sourceAudioName,
                    sourceAudioUri = state.sourceAudioUri,
                    refVoiceName = state.refVoiceName,
                    refVoiceUri = state.refVoiceUri,
                    qRange = state.qRange,
                    stemLevels = state.stemLevels,
                    mixUndoStack = state.mixUndoStack,
                    mixRedoStack = state.mixRedoStack,
                    youtubePrep = state.youtubePrep,
                    artifacts = state.artifacts,
                    uploadedFiles = state.uploadedFiles,
                    vaultCertificate = state.vaultCertificate,
                    waveformReactions = state.waveformReactions,
                    retentionPoints = state.retentionPoints,
                    selectedCoverStyleId = state.selectedCoverStyleId,
                    songSpec = state.songSpec,
                    coverVersions = state.coverVersions,
                    activeCoverVersionId = state.activeCoverVersionId,
                    myVoiceSession = state.myVoiceSession,
                    mixClips = state.mixClips,
                    mixEffects = state.mixEffects,
                    lastExportedVideoPath = state.lastExportedVideoPath,
                    videoType = state.videoType,
                    videoCustomPrompt = state.videoCustomPrompt,
                    videoLikenessConsent = state.videoLikenessConsent,
                    videoReferenceImages = state.videoReferenceImages,
                    videoSceneFrames = state.videoSceneFrames,
                    soundTransformMode = state.soundTransformMode,
                    lastSoundTransformPath = state.lastSoundTransformPath,
                )
                return state.copy(activeProjectId = initial.id, projects = listOf(initial))
            }
            val active = state.projects.find { it.id == state.activeProjectId } ?: state.projects.first()
            return state.copy(activeProjectId = active.id)
        }

        fun projectFromActiveMirror(state: StudioPersistedState): StudioProject {
            val existing = state.projects.find { it.id == state.activeProjectId }
            return (existing ?: StudioProject(id = state.activeProjectId)).copy(
                updatedAt = System.currentTimeMillis(),
                title = state.title,
                brief = state.brief,
                direction = state.direction,
                lyrics = state.lyrics,
                storyboard = state.storyboard,
                storyboardScenes = state.storyboardScenes,
                aspectRatio = state.aspectRatio,
                sceneCount = state.sceneCount,
                bpm = state.bpm,
                audioName = state.audioName,
                audioUri = state.audioUri,
                referenceImageName = state.referenceImageName,
                referenceImageUri = state.referenceImageUri,
                sourceAudioName = state.sourceAudioName,
                sourceAudioUri = state.sourceAudioUri,
                refVoiceName = state.refVoiceName,
                refVoiceUri = state.refVoiceUri,
                qRange = state.qRange,
                stemLevels = state.stemLevels,
                mixUndoStack = state.mixUndoStack,
                mixRedoStack = state.mixRedoStack,
                youtubePrep = state.youtubePrep,
                artifacts = state.artifacts,
                uploadedFiles = state.uploadedFiles,
                vaultCertificate = state.vaultCertificate,
                waveformReactions = state.waveformReactions,
                retentionPoints = state.retentionPoints,
                selectedCoverStyleId = state.selectedCoverStyleId,
                songSpec = state.songSpec,
                coverVersions = state.coverVersions,
                activeCoverVersionId = state.activeCoverVersionId,
                myVoiceSession = state.myVoiceSession,
                mixClips = state.mixClips,
                mixEffects = state.mixEffects,
                lastExportedVideoPath = state.lastExportedVideoPath,
                videoType = state.videoType,
                videoCustomPrompt = state.videoCustomPrompt,
                videoLikenessConsent = state.videoLikenessConsent,
                videoReferenceImages = state.videoReferenceImages,
                videoSceneFrames = state.videoSceneFrames,
                soundTransformMode = state.soundTransformMode,
                lastSoundTransformPath = state.lastSoundTransformPath,
            )
        }

        fun applyProjectToMirror(state: StudioPersistedState, project: StudioProject): StudioPersistedState =
            state.copy(
                activeProjectId = project.id,
                title = project.title,
                brief = project.brief,
                direction = project.direction,
                lyrics = project.lyrics,
                storyboard = project.storyboard,
                storyboardScenes = project.storyboardScenes,
                aspectRatio = project.aspectRatio,
                sceneCount = project.sceneCount,
                bpm = project.bpm,
                audioName = project.audioName,
                audioUri = project.audioUri,
                referenceImageName = project.referenceImageName,
                referenceImageUri = project.referenceImageUri,
                sourceAudioName = project.sourceAudioName,
                sourceAudioUri = project.sourceAudioUri,
                refVoiceName = project.refVoiceName,
                refVoiceUri = project.refVoiceUri,
                qRange = project.qRange,
                stemLevels = project.stemLevels,
                mixUndoStack = project.mixUndoStack,
                mixRedoStack = project.mixRedoStack,
                youtubePrep = project.youtubePrep,
                artifacts = project.artifacts,
                uploadedFiles = project.uploadedFiles,
                vaultCertificate = project.vaultCertificate,
                waveformReactions = project.waveformReactions,
                retentionPoints = project.retentionPoints,
                selectedCoverStyleId = project.selectedCoverStyleId,
                songSpec = project.songSpec,
                coverVersions = project.coverVersions,
                activeCoverVersionId = project.activeCoverVersionId,
                myVoiceSession = project.myVoiceSession,
                mixClips = project.mixClips,
                mixEffects = project.mixEffects,
                lastExportedVideoPath = project.lastExportedVideoPath,
                videoType = project.videoType,
                videoCustomPrompt = project.videoCustomPrompt,
                videoLikenessConsent = project.videoLikenessConsent,
                videoReferenceImages = project.videoReferenceImages,
                videoSceneFrames = project.videoSceneFrames,
                soundTransformMode = project.soundTransformMode,
                lastSoundTransformPath = project.lastSoundTransformPath,
            )
    }
}
