package com.littleredbigstudio.model

import kotlinx.serialization.Serializable

@Serializable
enum class StudioTab(val label: String) {
    HOME("Home"),
    CREATE("Create"),
    MIX("Mix"),
    VIDEO("Video"),
    ARTISTS("Artists"),
}

@Serializable
enum class BuddyStatus(val label: String) {
    IDLE("Ready"),
    LISTENING("Listening"),
    THINKING("Thinking"),
    WORKING("Working"),
    SUCCESS("Sorted"),
    ERROR("Needs another go"),
}

@Serializable
enum class BuddyTask(val title: String, val copy: String, val targetTab: StudioTab, val capability: String) {
    MUSIC("Make music", "Turn an idea, lyric or reference into music.", StudioTab.CREATE, "music"),
    VOICE("Work on vocals", "Transform, polish or develop a vocal.", StudioTab.MIX, "tts"),
    STEMS("Clean the track", "Separate and prepare the parts of your song.", StudioTab.MIX, "stems"),
    ARTWORK("Create artwork", "Build a visual world around your music.", StudioTab.VIDEO, "image"),
    VIDEO("Make a music video", "Turn your track and visuals into a story.", StudioTab.VIDEO, "video"),
    WRITING("Write with Buddy", "Draft, refine and sharpen your words.", StudioTab.CREATE, "chat"),
}

@Serializable
enum class VoiceCapability(val label: String, val statusLabel: String, val description: String) {
    SPEECH_TTS(
        "Speech TTS",
        "Active (Device TTS Fallback)",
        "Spoken Buddy replies with sentence-chunked complete playback.",
    ),
    SPEECH_CLONING(
        "Speech Voice Cloning",
        "Free External Route",
        "Clone an authorized speaking voice via Qwen3-TTS or Chatterbox.",
    ),
    SINGING_SYNTHESIS(
        "Singing Voice Synthesis",
        "Free External Route",
        "Synthesize melodic sung vocals from lyrics and notes via open runners.",
    ),
    SINGING_CONVERSION(
        "Singing Voice Conversion",
        "Free External Route",
        "Convert an existing sung vocal into another authorized voice via Applio/RVC or Seed-VC.",
    ),
    VOICE_IDENTITY_TRANSFER(
        "Voice Identity Transfer",
        "Free External Route",
        "Match vocal timbre/identity across speaking or singing takes (consent required).",
    ),
    VOCAL_SEPARATION(
        "Vocal Separation / Replacement",
        "Free External Route",
        "Isolate vocals and instrumentals with Demucs, then balance or replace stems.",
    ),
}

@Serializable
data class QRangeSettings(
    val range: Float = 64f,
    val warmth: Float = 58f,
    val glue: Float = 72f,
    val ceilingDb: Float = -0.3f,
    val pan: Float = 0f, // -100 (L) to +100 (R)
    val eqLow: Float = 0f, // -12 to +12 dB
    val eqMid: Float = 0f,
    val eqHigh: Float = 0f,
    val fadeInSec: Float = 0f, // 0 to 10s
    val fadeOutSec: Float = 0f, // 0 to 10s
)

@Serializable
data class StemLevels(
    val vocals: Float = 82f,
    val drums: Float = 76f,
    val bass: Float = 71f,
    val other: Float = 68f,
)

@Serializable
data class MixSnapshot(
    val qRange: QRangeSettings = QRangeSettings(),
    val stemLevels: StemLevels = StemLevels(),
    val label: String = "Edit",
    val savedAt: Long = System.currentTimeMillis(),
)

@Serializable
data class ChatAttachment(
    val id: String,
    val name: String,
    val mimeType: String,
    val uriString: String,
)

@Serializable
data class ResearchSource(
    val title: String,
    val url: String,
    val snippet: String,
    val provenance: String, // "Verified Summary", "Related Topic"
)

@Serializable
data class BuddyMessage(
    val id: String,
    val isUser: Boolean,
    val content: String,
    val createdAt: Long,
    val attachments: List<ChatAttachment> = emptyList(),
    val sources: List<ResearchSource> = emptyList(),
    val engineLabel: String? = null,
    val isError: Boolean = false,
)

@Serializable
data class BuddyVoiceProfile(
    val mode: String = "preset", // "preset" or "clone"
    val speakerId: String = "Buddy",
    val language: String = "English",
    val mood: String = "natural",
    val tone: String = "conversational",
    val referenceName: String? = null,
    val referenceUri: String? = null,
    val referenceTranscript: String = "",
    val cloneVerified: Boolean = false,
    val cloneConsentConfirmed: Boolean = false,
)

@Serializable
data class StudioMediaItem(
    val id: String,
    val name: String,
    val uriString: String,
    val kind: String, // "audio", "image", "text"
)

@Serializable
data class StudioArtifact(
    val id: String,
    val title: String,
    val kind: String, // "audio", "image", "video", "lyrics", "storyboard", "youtube"
    val provider: String,
    val contentText: String? = null,
    val uriString: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
)

@Serializable
data class StoryboardScene(
    val number: Int,
    val timestampLabel: String,
    val shotType: String,
    val action: String,
    val lighting: String,
    val videoPrompt: String,
)

@Serializable
data class YouTubePrepState(
    val videoTitle: String = "",
    val description: String = "",
    val tags: String = "",
    val hookScript: String = "",
    val thumbnailBrief: String = "",
)

@Serializable
data class StudioProject(
    val id: String = "default-project",
    val name: String = "My First Session",
    val updatedAt: Long = System.currentTimeMillis(),
    val title: String = "",
    val brief: String = "",
    val direction: String = "",
    val lyrics: String = "",
    val storyboard: String = "",
    val storyboardScenes: List<StoryboardScene> = emptyList(),
    val aspectRatio: String = "16:9", // "16:9", "9:16", "1:1"
    val sceneCount: Int = 10,
    val bpm: Int = 120,
    val notes: String = "",
    val audioName: String? = null,
    val audioUri: String? = null,
    val referenceImageName: String? = null,
    val referenceImageUri: String? = null,
    val sourceAudioName: String? = null,
    val sourceAudioUri: String? = null,
    val refVoiceName: String? = null,
    val refVoiceUri: String? = null,
    val qRange: QRangeSettings = QRangeSettings(),
    val stemLevels: StemLevels = StemLevels(),
    val mixUndoStack: List<MixSnapshot> = emptyList(),
    val mixRedoStack: List<MixSnapshot> = emptyList(),
    val youtubePrep: YouTubePrepState = YouTubePrepState(),
    val artifacts: List<StudioArtifact> = emptyList(),
    val uploadedFiles: List<StudioMediaItem> = emptyList(),
    val vaultCertificate: VaultCertificate? = null,
    val waveformReactions: List<WaveformReaction> = emptyList(),
    val retentionPoints: List<RetentionPoint> = emptyList(),
    val selectedCoverStyleId: String = "forbidden_fruit",
    val songSpec: SongCreationSpec = SongCreationSpec(),
    val coverVersions: List<CoverArtVersion> = emptyList(),
    val activeCoverVersionId: String? = null,
    val myVoiceSession: MyVoiceSongSession = MyVoiceSongSession(),
    val mixClips: List<MixTimelineClip> = emptyList(),
    val mixEffects: MixMasteringEffects = MixMasteringEffects(),
    val lastExportedVideoPath: String? = null,
    val videoType: VideoProductionType = VideoProductionType.FULL_MUSIC_VIDEO,
    val videoCustomPrompt: String = "",
    val videoLikenessConsent: Boolean = false,
    val videoReferenceImages: List<VideoReferenceImage> = emptyList(),
    val videoSceneFrames: List<GeneratedVideoSceneFrame> = emptyList(),
    val soundTransformMode: SoundTransformMode = SoundTransformMode.FULL_SONG,
    val lastSoundTransformPath: String? = null,
)

@Serializable
data class ProjectBackupEnvelope(
    val schemaVersion: Int = 1,
    val appName: String = "Little Red's Big Studio",
    val exportedAt: Long = System.currentTimeMillis(),
    val project: StudioProject,
)

@Serializable
data class CreatorProfile(
    val id: String = "local-creator",
    val displayName: String = "Independent Creator",
    val handle: String = "studio_creator",
    val stationName: String = "Independent Creator's Station",
    val bio: String = "Independent music, vocals, artwork, and visual worlds crafted in Little Red's Big Studio.",
    val websiteUrl: String = "",
    val avatarPath: String = "",
    val preferredName: String = "",
    val addressByName: Boolean = false,
    val isPublic: Boolean = true,
) {
    companion object {
        fun defaultStationNameFor(displayName: String): String {
            val clean = displayName.trim().ifBlank { "Independent Creator" }
            return if (clean.endsWith("'s Station", ignoreCase = true) || clean.endsWith("’s Station", ignoreCase = true)) {
                clean
            } else {
                "${clean}'s Station"
            }
        }
    }
}

@Serializable
data class BuddyMemory(
    val id: String,
    val fact: String,
    val category: String = "Style", // "Style", "Goal", "Sound", "Personal"
    val active: Boolean = true,
    val createdAt: Long = System.currentTimeMillis(),
)

@Serializable
data class SpotlightComment(
    val id: String,
    val postId: String,
    val authorUid: String,
    val authorName: String,
    val text: String,
    val createdAt: Long = System.currentTimeMillis(),
)

@Serializable
data class CommunitySpotlightPost(
    val id: String,
    val authorUid: String,
    val authorName: String,
    val authorHandle: String,
    val stationName: String,
    val authorAvatarPath: String = "",
    val kind: String = "music",
    val title: String,
    val description: String = "",
    val assetUrl: String = "",
    val visibility: String = "public",
    val heartCount: Int = 0,
    val heartedByMe: Boolean = false,
    val comments: List<SpotlightComment> = emptyList(),
    val createdAt: Long = System.currentTimeMillis(),
)

@Serializable
enum class SoundTransformMode(val label: String, val subtitle: String) {
    FULL_SONG("Full Track", "Drums, bass, harmony pad & melody"),
    LEAD_INSTRUMENT("Lead Instrument", "Expressive quantized solo instrument"),
    DRUM_GROOVE("Rhythm & Drums", "Punchy groove built from your transients"),
    BASS_AND_MELODY("Bass + Hook", "Deep sub-bass paired with melodic motif"),
    AMBIENT_PAD("Ambient Texture", "Lush cinematic chord bed from your sound"),
}

@Serializable
enum class VideoProductionType(val label: String, val guidance: String) {
    FULL_MUSIC_VIDEO("Full Music Video", "Full-length multi-scene visual story synced to lyrics & audio"),
    CINEMATIC_STORY("Cinematic Story", "Film-style narrative scenes with dramatic camera pacing"),
    VERTICAL_SHORTS("Shorts / Reels", "High-energy 9:16 hook-first vertical video"),
    LYRIC_CINEMA("Lyric Cinema", "Spotlight lyric typography with atmospheric visual plates"),
    AUDIO_VISUALIZER("Spectrum Visualizer", "Hypnotic beat-synced studio visuals & reactive bars"),
    PROMO_TEASER("Promo Teaser", "Punchy high-contrast launch trailer for socials"),
    CUSTOM_CONCEPT("Custom Prompt", "Direct your own scene style, cast & world"),
}

@Serializable
data class VideoReferenceImage(
    val id: String,
    val name: String,
    val localPath: String,
    val consentConfirmed: Boolean = false,
)

@Serializable
data class GeneratedVideoSceneFrame(
    val id: String,
    val sceneNumber: Int,
    val prompt: String,
    val imagePath: String,
    val createdAt: Long = System.currentTimeMillis(),
)

@Serializable
data class StationItem(
    val id: String,
    val kind: String, // "music", "video", "artwork", "beat", "other"
    val title: String,
    val description: String = "",
    val assetUrl: String,
    val visibility: String = "public",
    val createdAt: Long = System.currentTimeMillis(),
)

@Serializable
data class EntitlementState(
    val signedIn: Boolean = false,
    val email: String? = null,
    val trialActive: Boolean = false,
    val trialEndsAt: String? = null,
    val unlimited: Boolean = false,
    val buddyUnleashed: Boolean = false,
    val modeLabel: String = "Local-first",
)

@Serializable
data class OwnerSecurityState(
    val pinHash: String? = null,
    val pinSalt: String? = null,
    val redThinkingEnabled: Boolean = true,
    val webResearchEnabled: Boolean = true,
)

@Serializable
data class ConfigCheckpoint(
    val id: String,
    val label: String,
    val createdAt: Long = System.currentTimeMillis(),
    val voiceProfile: BuddyVoiceProfile,
    val redThinkingEnabled: Boolean,
    val qRange: QRangeSettings,
    val stemLevels: StemLevels,
)

@Serializable
data class StudioPersistedState(
    val activeProjectId: String = "default-project",
    val projects: List<StudioProject> = emptyList(),
    // Mirror active project fields for backward compatibility with existing UI reads
    val title: String = "",
    val brief: String = "",
    val direction: String = "",
    val lyrics: String = "",
    val storyboard: String = "",
    val storyboardScenes: List<StoryboardScene> = emptyList(),
    val aspectRatio: String = "16:9",
    val sceneCount: Int = 10,
    val bpm: Int = 120,
    val audioName: String? = null,
    val audioUri: String? = null,
    val referenceImageName: String? = null,
    val referenceImageUri: String? = null,
    val sourceAudioName: String? = null,
    val sourceAudioUri: String? = null,
    val refVoiceName: String? = null,
    val refVoiceUri: String? = null,
    val qRange: QRangeSettings = QRangeSettings(),
    val stemLevels: StemLevels = StemLevels(),
    val mixUndoStack: List<MixSnapshot> = emptyList(),
    val mixRedoStack: List<MixSnapshot> = emptyList(),
    val youtubePrep: YouTubePrepState = YouTubePrepState(),
    val voiceProfile: BuddyVoiceProfile = BuddyVoiceProfile(),
    val chatMessages: List<BuddyMessage> = emptyList(),
    val artifacts: List<StudioArtifact> = emptyList(),
    val uploadedFiles: List<StudioMediaItem> = emptyList(),
    val profile: CreatorProfile = CreatorProfile(),
    val stationItems: List<StationItem> = emptyList(),
    val entitlement: EntitlementState = EntitlementState(),
    val ownerSecurity: OwnerSecurityState = OwnerSecurityState(),
    val checkpoints: List<ConfigCheckpoint> = emptyList(),
    val accessToken: String? = null,
    val refreshToken: String? = null,
    val userId: String? = null,
    val roomPaletteId: String = "crimson_obsidian",
    val oledTrueBlack: Boolean = false,
    val mindNodes: List<MindNode> = emptyList(),
    val vaultCertificate: VaultCertificate? = null,
    val waveformReactions: List<WaveformReaction> = emptyList(),
    val retentionPoints: List<RetentionPoint> = emptyList(),
    val selectedCoverStyleId: String = "forbidden_fruit",
    val completedChallenges: List<String> = emptyList(),
    val dailyRedismIndex: Int = 0,
    val ownerBuddyModel: OwnerBuddyVoiceModel? = null,
    val ownerWorkerConfig: OwnerWorkerConfig = OwnerWorkerConfig(),
    val userVoiceProfiles: List<UserVoiceProfile> = emptyList(),
    val activeVoiceProfileId: String? = null,
    val rvcPresets: List<RvcPreset> = emptyList(),
    val studioJobs: List<StudioAsyncJob> = emptyList(),
    val songSpec: SongCreationSpec = SongCreationSpec(),
    val coverVersions: List<CoverArtVersion> = emptyList(),
    val activeCoverVersionId: String? = null,
    val myVoiceSession: MyVoiceSongSession = MyVoiceSongSession(),
    val mixClips: List<MixTimelineClip> = emptyList(),
    val mixEffects: MixMasteringEffects = MixMasteringEffects(),
    val lastExportedVideoPath: String? = null,
    val videoType: VideoProductionType = VideoProductionType.FULL_MUSIC_VIDEO,
    val videoCustomPrompt: String = "",
    val videoLikenessConsent: Boolean = false,
    val videoReferenceImages: List<VideoReferenceImage> = emptyList(),
    val videoSceneFrames: List<GeneratedVideoSceneFrame> = emptyList(),
    val soundTransformMode: SoundTransformMode = SoundTransformMode.FULL_SONG,
    val lastSoundTransformPath: String? = null,
    val memories: List<BuddyMemory> = emptyList(),
    val joinedStationHandles: List<String> = emptyList(),
    val blockedUserIds: List<String> = emptyList(),
    val spotlightPosts: List<CommunitySpotlightPost> = emptyList(),
)

@Serializable
data class CollaboratorSplit(
    val id: String,
    val name: String,
    val role: String,
    val percentage: Float,
)

@Serializable
data class VaultCertificate(
    val id: String,
    val sha256Hash: String,
    val createdAt: Long = System.currentTimeMillis(),
    val isrcCode: String = "",
    val ownerName: String = "Independent Creator",
    val splits: List<CollaboratorSplit> = emptyList(),
)

@Serializable
data class WaveformReaction(
    val id: String,
    val secondMark: Int,
    val emoji: String,
    val author: String = "Creator",
    val note: String = "",
    val createdAt: Long = System.currentTimeMillis(),
)

@Serializable
data class RetentionPoint(
    val progressFraction: Float, // 0f..1f across video/song length
    val retentionPercent: Float, // 0f..100f
)

@Serializable
data class MindNode(
    val id: String,
    val title: String,
    val body: String,
    val category: String, // "thinking", "lyric", "hook", "voice", "project"
    val x: Float,         // normalized 0f..1f canvas coordinates
    val y: Float,
    val connectedIds: List<String> = emptyList(),
    val createdAt: Long = System.currentTimeMillis(),
)

@Serializable
data class ProducerCritique(
    val id: String,
    val timestampLabel: String,
    val category: String,
    val severity: String, // "HIGH", "MED", "WIN"
    val headline: String,
    val detail: String,
    val fixPrompt: String? = null,
)

@Serializable
enum class VoiceSampleKind(val label: String, val guidance: String) {
    SPEAKING("Speaking", "Natural conversational speech across calm & expressive phrases (best for Buddy TTS & talking clarity)."),
    SINGING("Singing", "Sustained notes, vibrato, and melodic pitch range across chest & head voice (ideal for song vocals)."),
    HUMMING("Humming", "Humming preserves clean pitch envelope and resonance without phonetic words (good melody/formant guide, pair with speech/singing for full diction)."),
    RAPPING("Rapping", "Crisp rhythmic plosives, fast transient consonants, and breath phrasing."),
    BEATBOXING("Beatboxing", "Percussive vocal transients & sub-bass mouth rhythms (sound/SFX reference rather than melodic lyric singing)."),
}

@Serializable
data class OwnerBuddyVoiceModel(
    val id: String,
    val displayName: String,
    val architecture: String,
    val format: String,
    val sampleRateHz: Int,
    val f0PitchGuided: Boolean,
    val embedderHint: String,
    val primaryPath: String,
    val indexPath: String? = null,
    val configPath: String? = null,
    val fileSizeBytes: Long,
    val sha256: String,
    val validated: Boolean,
    val validationSummary: String,
    val testApproved: Boolean = false,
    val activeDefault: Boolean = false,
    val importedAt: Long = System.currentTimeMillis(),
)

@Serializable
data class OwnerWorkerConfig(
    val workerUrl: String = "",
    val sharedToken: String = "",
    val lastHealthStatus: String = "Not connected (free self-hosted Applio / CoverGen Colab worker optional)",
    val lastCheckedAt: Long = 0L,
    val connected: Boolean = false,
)

@Serializable
data class VoiceSampleDiagnostics(
    val durationSec: Float = 0f,
    val sampleRateHz: Int = 44100,
    val channels: Int = 1,
    val rmsDb: Float = -60f,
    val peakDb: Float = -60f,
    val clippingPercent: Float = 0f,
    val noiseFloorDb: Float = -60f,
    val snrDb: Float = 0f,
    val voicedRatio: Float = 0f,
    val f0MedianHz: Float = 0f,
    val f0MinHz: Float = 0f,
    val f0MaxHz: Float = 0f,
    val multiSpeakerScore: Float = 0f,
    val verdict: String = "UNANALYZED", // "SUITABLE_TRAINING", "SUITABLE_REFERENCE", "NEEDS_LONGER_SAMPLE", "NOISY_OR_CLIPPED"
    val summary: String = "",
    val warnings: List<String> = emptyList(),
)

@Serializable
data class UserVoiceProfile(
    val id: String,
    val ownerUid: String = "local-device",
    val name: String,
    val sampleKind: VoiceSampleKind = VoiceSampleKind.SINGING,
    val recordingPaths: List<String> = emptyList(),
    val diagnostics: VoiceSampleDiagnostics = VoiceSampleDiagnostics(),
    val status: String = "LOCAL_REFERENCE", // "LOCAL_REFERENCE", "VALIDATED_READY", "QUEUED", "TRAINING", "TRAINED_RVC_READY", "FAILED"
    val modelPath: String? = null,
    val indexPath: String? = null,
    val sampleRateHz: Int = 40000,
    val architecture: String = "RVC v2",
    val pitchMethod: String = "RMVPE",
    val embedder: String = "ContentVec",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
)

@Serializable
data class SongMetadataInfo(
    val fileName: String = "",
    val durationMs: Long = 0L,
    val sampleRateHz: Int = 44100,
    val channels: Int = 2,
    val fileSizeBytes: Long = 0L,
    val mimeType: String = "audio/*",
    val hasVocalsDetected: Boolean = true,
    val vocalEnergyRatio: Float = 0.5f,
    val instrumentalOnly: Boolean = false,
)

@Serializable
data class RvcConversionSettings(
    val similarityIndexRate: Float = 0.75f,
    val pitchSemitones: Int = 0,
    val formantShift: Float = 0.0f,
    val retrievalStrength: Float = 0.75f,
    val pitchMethod: String = "RMVPE", // "RMVPE", "FCPE", "Crepe", "Harvest", "PM"
    val embedder: String = "ContentVec", // "ContentVec", "HuBERT", "Spin"
    val protectVoiceless: Float = 0.33f,
    val rmsMixEnvelope: Float = 0.25f,
    val autotune: Boolean = false,
    val vocalClarity: Float = 0.55f,
    val noiseReduction: Float = 0.35f,
    val outputFormat: String = "WAV_24", // "WAV_24", "WAV_16", "M4A_AAC"
    val separationQuality: String = "Balanced", // "Fast", "Balanced", "Ultra (4-Stem)"
    val processingMode: String = "Lead Vocal Swap", // "Lead Vocal Swap", "Full Blend", "Overdub on Instrumental"
    val masteringPreset: String = "Universal -14 LUFS",
    // Applio Pro Vocal Pre-Clean & Pitch Polishing
    val deEss: Boolean = true,
    val deReverb: Float = 0.25f,
    val autoPitchKey: String = "Chromatic", // "Chromatic", "C Minor", "A Minor", "D Major", "F# Minor", "G Major"
    // Controlla Voice Multi-Voice Harmony & Dual Blend
    val harmonyMode: String = "Off", // "Off", "Duet +3rd", "Power +5th", "Trio Stack", "Octave +12", "Sub -12"
    val harmonyMix: Float = 0.35f,
    val secondaryBlendProfileId: String? = null,
    val secondaryBlendRatio: Float = 0.30f,
)

@Serializable
data class RvcPreset(
    val id: String,
    val name: String,
    val settings: RvcConversionSettings,
)

@Serializable
data class MyVoiceSongSession(
    val songUri: String? = null,
    val songMeta: SongMetadataInfo = SongMetadataInfo(),
    val rightsConfirmed: Boolean = false,
    val rightsConfirmedAtUtc: String? = null,
    val rightsProjectId: String? = null,
    val rightsDeclarationText: String = "I confirm that I own the rights to this song or have full authorization from the copyright holders to separate vocals, apply voice conversion, and export derivatives. This declaration records my responsibility and is not legal proof of ownership.",
    val activeVoiceProfileId: String? = null,
    val conversionSettings: RvcConversionSettings = RvcConversionSettings(),
    val cachedSourceSongHash: String? = null,
    val cachedInstrumentalPath: String? = null,
    val cachedOriginalVocalsPath: String? = null,
    val cachedConvertedVocalsPath: String? = null,
    val cachedOverdubVocalPath: String? = null,
    val cachedFinalMixPath: String? = null,
    val cachedDrumsPath: String? = null,
    val cachedBassPath: String? = null,
    val cachedOtherPath: String? = null,
    val cachedHarmonyVocalsPath: String? = null,
    val separationEngineLabel: String = "Not yet separated",
    val conversionEngineLabel: String = "Not yet converted",
    val selectedAuditionTrack: String = "ORIGINAL", // "ORIGINAL", "INSTRUMENTAL", "ISOLATED_VOCALS", "CONVERTED_VOCALS", "FINAL_MIX"
    val activeJobId: String? = null,
    val statusNote: String = "Step 1: Upload a song to inspect its audio and begin.",
)

@Serializable
data class StudioAsyncJob(
    val id: String,
    val kind: String, // "SEPARATE_STEMS", "TRAIN_VOICE", "CONVERT_VOICE", "EXPORT_MIX"
    val status: String, // "QUEUED", "RUNNING", "COMPLETED", "FAILED"
    val progress: Float = 0f,
    val stageLabel: String = "",
    val errorMessage: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
)

@Serializable
data class SongCreationSpec(
    val genre: String = "Alt-R&B / Obsidian Pop",
    val mood: String = "Fierce & Heartfelt",
    val bpm: Int = 120,
    val instrumentation: String = "Deep analog bass, warm piano chords, crisp snare, lush pads",
    val vocalStyle: String = "Singing", // "Singing", "Rapping", "Melodic Rap"
    val backingVocals: Boolean = true,
    val instrumentalOnly: Boolean = false,
    val introNotes: String = "Sparse moody keys + atmospheric shimmer",
    val verseNotes: String = "Intimate storytelling close on mic",
    val preChorusNotes: String = "Rising tension snare build",
    val chorusNotes: String = "Anthemic big-heart hook with stacked harmonies",
    val bridgeNotes: String = "Half-time stripped vocal spotlight",
    val outroNotes: String = "Fading vocal ad-libs & warm bass tail",
    val targetDurationSec: Int = 180,
    // Suno & Google Flow Music Pro Controls ($0 Unlimited)
    val styleInfluence: Float = 0.75f,
    val creativeWeirdness: Float = 0.35f,
    val excludeStyles: String = "",
    val musicalKey: String = "C Minor",
    val timeSignature: String = "4/4",
)

@Serializable
data class CoverArtVersion(
    val id: String,
    val titleOverlay: String,
    val subtitleOverlay: String = "",
    val fontStyle: String = "cinzel", // "cinzel", "outfit"
    val textColorHex: String = "#FFD166",
    val textPosition: String = "BOTTOM", // "TOP", "CENTER", "BOTTOM"
    val imagePath: String, // private app file path
    val promptUsed: String,
    val createdAt: Long = System.currentTimeMillis(),
)

@Serializable
data class MixTimelineClip(
    val id: String,
    val lane: String, // "INSTRUMENTAL", "VOCAL", "OVERDUB", "STEM"
    val name: String,
    val sourcePathOrUri: String,
    val durationMs: Long = 0L,
    val trimStartMs: Long = 0L,
    val trimEndMs: Long = 0L,
    val timelineOffsetMs: Long = 0L,
    val volume: Float = 1.0f,
    val pan: Float = 0.0f, // -1f..1f
    val fadeInSec: Float = 0.0f,
    val fadeOutSec: Float = 0.0f,
    val muted: Boolean = false,
)

@Serializable
data class MixMasteringEffects(
    val reverbMix: Float = 0.12f,
    val delayMix: Float = 0.0f,
    val delayMs: Int = 260,
    val compressorRatio: Float = 2.5f,
    val noiseGateThresholdDb: Float = -55f,
    val vocalPresenceDb: Float = 1.5f,
    val crossfadeSec: Float = 0.5f,
    val targetLufs: Float = -14.0f,
    val lastMeasuredLufs: Float? = null,
    val lastMeasuredTruePeakDb: Float? = null,
    val lastRenderedWavPath: String? = null,
    val lastRenderedM4aPath: String? = null,
    val customTuningEnabled: Boolean = true,
    val tuningReferenceHz: Float = 432.0f,
)

